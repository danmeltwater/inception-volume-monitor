locals {
  # TODO(human): Regenerate this ciphertext for the IVM admin password before first apply.
  # Generate using:
  #   az keyvault key encrypt \
  #     --name csubs-kv-core-prod-ne-key \
  #     --vault-name csubs-kv-core-prod-ne \
  #     --algorithm RSA-OAEP \
  #     --data-type plaintext \
  #     --value "<NEW_STRONG_PASSWORD>" | jq .result
  # The placeholder below WILL fail to decrypt — replace before terraform apply.
  database-encrypted-password = "REPLACE_WITH_KV_ENCRYPTED_CIPHERTEXT"

  db_administrator_login = "inception_volume_monitor_db_admin"
  version                = "16"
  storage_mb             = 32768 # 32 GB — volume-monitor is low-write
  storage_tier           = "P4"
  sku_name               = "GP_Standard_D2ds_v5"
  sku_name_replica       = "GP_Standard_D2ds_v5"

  backup_retention              = 7
  geo_redundant_backup          = "Disabled"
  zone                          = "1"
  auto_grow_enabled             = true
  public_network_access_enabled = false
  active_directory_auth_enabled = false
  password_auth_enabled         = true
  algorithm                     = "RSA-OAEP"
  collation                     = "en_US.utf8"
  charset                       = "UTF8"
  threshold                     = 0.85

  db_extensions_common = [
    {
      name  = "azure.extensions"
      value = "PG_STAT_STATEMENTS,UUID-OSSP"
    },
    {
      name  = "pg_stat_statements.max"
      value = "10000"
    },
    {
      name  = "pg_stat_statements.track"
      value = "all"
    },
    {
      name  = "idle_in_transaction_session_timeout"
      value = "1800000"
    },
    {
      name  = "track_io_timing"
      value = "on"
    }
  ]

  db_extensions_primary = concat(local.db_extensions_common, [
    {
      name  = "wal_level"
      value = "replica"
    },
    {
      name  = "log_min_error_statement"
      value = "error"
    },
    {
      name  = "log_error_verbosity"
      value = "verbose"
    },
    {
      name  = "wal_compression"
      value = "on"
    }
  ])

  db_extensions_replica = concat(local.db_extensions_common, [
    {
      name  = "hot_standby_feedback"
      value = "on"
    },
    {
      name  = "max_standby_streaming_delay"
      value = "30000"
    },
    {
      name  = "max_standby_archive_delay"
      value = "30000"
    },
    {
      name  = "log_min_error_statement"
      value = "error"
    },
    {
      name  = "log_error_verbosity"
      value = "verbose"
    },
    {
      name  = "wal_receiver_status_interval"
      value = "5"
    }
  ])

  diagnostics_log_categories = [
    "PostgreSQLLogs",
    "PostgreSQLFlexSessions",
    "PostgreSQLFlexQueryStoreRuntime",
    "PostgreSQLFlexQueryStoreWaitStats",
    "PostgreSQLFlexTableStats",
    "PostgreSQLFlexDatabaseXacts"
  ]

  # Prod runs one read-only replica; flip to 0 if it ever needs to be torn down.
  replica_count = 1
  replica_names = [for i in range(local.replica_count) : "${module.naming_database.non_indexed_generated_names.ivm.postgresql_server}-${i}-replica"]

  replica_extension_combinations = flatten([
    for idx, server in azurerm_postgresql_flexible_server.ivm_db_replica : [
      for ext in local.db_extensions_replica : {
        key       = "${idx}-${ext.name}"
        server_id = server.id
        name      = ext.name
        value     = ext.value
      }
    ]
  ])

  databases_ids = merge(
    {
      "db_primary" = azurerm_postgresql_flexible_server.ivm_db_primary.id
    },
    {
      for idx, server in azurerm_postgresql_flexible_server.ivm_db_replica :
      "db_replica_${idx}" => server.id
    }
  )
}

data "azurerm_key_vault_encrypted_value" "database_password" {
  algorithm        = local.algorithm
  key_vault_key_id = data.tfe_outputs.csubs_core.nonsensitive_values.default_key_vault_key_id
  encrypted_data   = local.database-encrypted-password
}

resource "azurerm_postgresql_flexible_server" "ivm_db_primary" {
  name                          = module.naming_database.non_indexed_generated_names.ivm.postgresql_server
  provider                      = azurerm.Shared-PROD
  resource_group_name           = var.azure_shared_rg_name
  location                      = var.azure_location
  version                       = local.version
  administrator_login           = local.db_administrator_login
  administrator_password        = data.azurerm_key_vault_encrypted_value.database_password.decoded_plain_text_value
  zone                          = local.zone
  storage_mb                    = local.storage_mb
  storage_tier                  = local.storage_tier
  sku_name                      = local.sku_name
  backup_retention_days         = local.backup_retention
  auto_grow_enabled             = local.auto_grow_enabled
  public_network_access_enabled = local.public_network_access_enabled

  maintenance_window {
    day_of_week  = 0
    start_hour   = 23
    start_minute = 0
  }

  authentication {
    active_directory_auth_enabled = local.active_directory_auth_enabled
    password_auth_enabled         = local.password_auth_enabled
  }

  tags = var.default_tags
}

resource "azurerm_postgresql_flexible_server_database" "ivm_db_primary" {
  server_id = azurerm_postgresql_flexible_server.ivm_db_primary.id
  provider  = azurerm.Shared-PROD
  name      = azurerm_postgresql_flexible_server.ivm_db_primary.name
  collation = local.collation
  charset   = local.charset

  lifecycle {
    prevent_destroy = true
  }

  depends_on = [
    azurerm_postgresql_flexible_server.ivm_db_primary,
  ]
}

resource "azurerm_postgresql_flexible_server_configuration" "ivm_db_primary_extensions" {
  server_id = azurerm_postgresql_flexible_server.ivm_db_primary.id
  provider  = azurerm.Shared-PROD
  count     = length(local.db_extensions_primary)
  name      = local.db_extensions_primary[count.index].name
  value     = local.db_extensions_primary[count.index].value
  depends_on = [
    azurerm_postgresql_flexible_server_database.ivm_db_primary,
  ]
}

module "private_endpoint_ivm_db_primary" {
  source                = "app.terraform.io/meltwater/private-endpoint-with-dns/azurerm"
  version               = "4.0.2"
  resource_type         = "postgresql_server"
  resource_id           = azurerm_postgresql_flexible_server.ivm_db_primary.id
  location              = var.azure_location
  subnet_id             = data.tfe_outputs.csubs_core.nonsensitive_values.default_subnet_id
  private_endpoint_name = "${azurerm_postgresql_flexible_server.ivm_db_primary.name}-db"
  resource_group_name   = var.azure_shared_rg_name
  environment           = var.azure_environment

  tags = var.default_tags

  providers = {
    azurerm.private_endpoint = azurerm.Shared-PROD
    azurerm.connectivity     = azurerm.Connectivity
  }
}

resource "azurerm_monitor_metric_alert" "pg_storage_alert_ivm_db_primary" {
  name                = "pg-storage-usage-alert-ivm-db-primary"
  resource_group_name = var.azure_shared_rg_name
  scopes              = [azurerm_postgresql_flexible_server.ivm_db_primary.id]
  description         = "The IVM Primary DB ${azurerm_postgresql_flexible_server.ivm_db_primary.name} storage usage has exceeded ${local.threshold}."
  severity            = 2
  frequency           = "PT5M"
  window_size         = "PT15M"

  criteria {
    metric_namespace = "Microsoft.DBforPostgreSQL/flexibleServers"
    metric_name      = "storage_used"
    aggregation      = "Average"
    operator         = "GreaterThan"
    threshold        = local.threshold * azurerm_postgresql_flexible_server.ivm_db_primary.storage_mb * 1024 * 1024
  }

  action {
    action_group_id = data.tfe_outputs.csubs_core.nonsensitive_values.monitor_action_group_opsgenie_id
  }

  tags     = var.default_tags
  provider = azurerm.Shared-PROD
}

resource "azurerm_log_analytics_workspace" "db" {
  name                = "${azurerm_postgresql_flexible_server.ivm_db_primary.name}-log-analytics-workspace"
  provider            = azurerm.Shared-PROD
  resource_group_name = var.azure_shared_rg_name
  location            = var.azure_location
  sku                 = "PerGB2018"
  daily_quota_gb      = 1
  retention_in_days   = 30

  tags = var.default_tags

  depends_on = [
    azurerm_postgresql_flexible_server_database.ivm_db_primary,
  ]
}

resource "azurerm_monitor_diagnostic_setting" "db_diagnostics" {
  for_each = local.databases_ids

  name                       = "${each.key}-pg-diagnostics"
  provider                   = azurerm.Shared-PROD
  target_resource_id         = each.value
  log_analytics_workspace_id = azurerm_log_analytics_workspace.db.id

  dynamic "enabled_log" {
    for_each = local.diagnostics_log_categories
    content {
      category = enabled_log.value
    }
  }

  enabled_metric {
    category = "AllMetrics"
  }

  depends_on = [
    azurerm_postgresql_flexible_server_configuration.ivm_db_primary_extensions,
    azurerm_postgresql_flexible_server_configuration.ivm_db_replica_extensions,
  ]
}
