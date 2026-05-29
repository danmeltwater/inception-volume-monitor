resource "azurerm_postgresql_flexible_server" "ivm_db_replica" {
  for_each = { for i in range(local.replica_count) : i => local.replica_names[i] }

  name                          = each.value
  provider                      = azurerm.Shared-PROD
  resource_group_name           = var.azure_shared_rg_name
  location                      = var.azure_location
  version                       = local.version
  administrator_login           = local.db_administrator_login
  administrator_password        = data.azurerm_key_vault_encrypted_value.database_password.decoded_plain_text_value
  zone                          = local.zone
  storage_mb                    = local.storage_mb
  storage_tier                  = local.storage_tier
  sku_name                      = local.sku_name_replica
  backup_retention_days         = local.backup_retention
  auto_grow_enabled             = local.auto_grow_enabled
  public_network_access_enabled = local.public_network_access_enabled
  create_mode                   = "Replica"

  maintenance_window {
    day_of_week  = 0
    start_hour   = 23
    start_minute = 0
  }

  authentication {
    active_directory_auth_enabled = local.active_directory_auth_enabled
    password_auth_enabled         = local.password_auth_enabled
  }

  source_server_id = azurerm_postgresql_flexible_server.ivm_db_primary.id

  depends_on = [
    azurerm_postgresql_flexible_server.ivm_db_primary
  ]

  tags = var.default_tags
}

resource "azurerm_postgresql_flexible_server_configuration" "ivm_db_replica_extensions" {
  for_each = {
    for combo in local.replica_extension_combinations : combo.key => combo
  }

  provider  = azurerm.Shared-PROD
  name      = each.value.name
  value     = each.value.value
  server_id = each.value.server_id

  depends_on = [
    azurerm_postgresql_flexible_server.ivm_db_replica,
  ]
}

module "private_endpoint_ivm_db_replica" {
  for_each = { for i in range(local.replica_count) : i => azurerm_postgresql_flexible_server.ivm_db_replica[i].id }

  source                = "app.terraform.io/meltwater/private-endpoint-with-dns/azurerm"
  version               = "4.0.2"
  resource_type         = "postgresql_server"
  resource_id           = each.value
  location              = var.azure_location
  subnet_id             = data.tfe_outputs.csubs_core.nonsensitive_values.default_subnet_id
  private_endpoint_name = "${azurerm_postgresql_flexible_server.ivm_db_replica[each.key].name}-db"
  resource_group_name   = var.azure_shared_rg_name
  environment           = var.azure_environment

  tags = var.default_tags

  providers = {
    azurerm.private_endpoint = azurerm.Shared-PROD
    azurerm.connectivity     = azurerm.Connectivity
  }
}

resource "azurerm_monitor_metric_alert" "pg_storage_alert_ivm_db_replica" {
  for_each = { for i in range(local.replica_count) : i => azurerm_postgresql_flexible_server.ivm_db_replica[i].id }

  name                = "pg-storage-usage-alert-ivm-replica-${each.key}"
  resource_group_name = var.azure_shared_rg_name
  scopes              = [each.value]
  description         = "The IVM Replica DB ${azurerm_postgresql_flexible_server.ivm_db_replica[each.key].name} storage usage has exceeded ${local.threshold}."
  severity            = 2
  frequency           = "PT5M"
  window_size         = "PT15M"

  criteria {
    metric_namespace = "Microsoft.DBforPostgreSQL/flexibleServers"
    metric_name      = "storage_used"
    aggregation      = "Average"
    operator         = "GreaterThan"
    threshold        = local.threshold * azurerm_postgresql_flexible_server.ivm_db_replica[each.key].storage_mb * 1024 * 1024
  }

  action {
    action_group_id = data.tfe_outputs.csubs_core.nonsensitive_values.monitor_action_group_opsgenie_id
  }

  tags     = var.default_tags
  provider = azurerm.Shared-PROD

  depends_on = [
    azurerm_postgresql_flexible_server.ivm_db_replica
  ]
}
