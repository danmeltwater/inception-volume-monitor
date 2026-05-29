module "naming_database" {
  source      = "app.terraform.io/meltwater/naming/azurerm"
  version     = "2.0.2"
  environment = var.azure_environment
  location    = var.azure_location
  prefix      = "csubs"
  generator = {
    "ivm" = {
      "postgresql_server"    = 1
      "private_dns_a_record" = 1
      "private_endpoint"     = 1
    }
  }
}
