provider "azurerm" {
  subscription_id = var.azure_subscription_id
  tenant_id       = var.azure_tenant_id
  features {}
}

provider "azurerm" {
  subscription_id = var.azure_shared_subscription_id
  tenant_id       = var.azure_tenant_id
  alias           = "Shared-PROD"
  features {}
}

provider "azurerm" {
  subscription_id = var.azure_connectivity_subscription_id
  tenant_id       = var.azure_tenant_id
  alias           = "Connectivity"
  features {}
}

provider "kubernetes" {
  config_path    = local.is_github_action ? null : "~/.kube/config"
  config_context = local.is_github_action ? null : var.kube_context
}

terraform {
  required_version = "1.15.3"
  required_providers {
    archive = {
      source  = "hashicorp/archive"
      version = "~> 2.8.0"
    }
    azurerm = {
      source  = "hashicorp/azurerm"
      version = "~> 4.73.0"
    }
    external = {
      source  = "hashicorp/external"
      version = "~> 2.4.0"
    }
    http = {
      source  = "hashicorp/http"
      version = "~> 3.6.0"
    }
    kubernetes = {
      source  = "hashicorp/kubernetes"
      version = "3.1.0"
    }
    tfe = {
      source  = "hashicorp/tfe"
      version = "~> 0.76.2"
    }
  }
}

data "tfe_outputs" "csubs_core" {
  organization = var.azure_subscription_org
  workspace    = var.azure_content_subscription_main_workspace
}
