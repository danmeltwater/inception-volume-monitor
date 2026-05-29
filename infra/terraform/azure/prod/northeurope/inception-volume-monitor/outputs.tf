output "ivm_db_primary_name" {
  value = azurerm_postgresql_flexible_server.ivm_db_primary.name
}

output "ivm_db_primary_fqdn" {
  value = module.private_endpoint_ivm_db_primary.private_endpoint.postgresql_server.private_endpoint.custom_dns_configs[0].fqdn
}

output "ivm_db_primary_private_fqdn" {
  value = "${module.private_endpoint_ivm_db_primary.all_dns_records[0].dns_record_name}.${module.private_endpoint_ivm_db_primary.all_dns_records[0].zone}"
}

output "ivm_db_replica_names" {
  value = [for i in range(local.replica_count) : azurerm_postgresql_flexible_server.ivm_db_replica[i].name]
}

output "ivm_db_replica_fqdns" {
  value = [for i in range(local.replica_count) : module.private_endpoint_ivm_db_replica[i].private_endpoint.postgresql_server.private_endpoint.custom_dns_configs[0].fqdn]
}

output "ivm_db_replica_private_fqdns" {
  value = [for i in range(local.replica_count) : "${module.private_endpoint_ivm_db_replica[i].all_dns_records[0].dns_record_name}.${module.private_endpoint_ivm_db_replica[i].all_dns_records[0].zone}"]
}
