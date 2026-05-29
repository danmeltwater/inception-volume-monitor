variable "azure_location" {
  default = "northeurope"
}

variable "azure_environment" {
  default = "prod"
}

variable "azure_subscription_org" {
  default = "Meltwater"
}

variable "azure_content_subscription_main_workspace" {
  default = "TFS-Inception-main-prod-azure"
}

variable "azure_tenant_id" {
  default = "4ecd6548-e33b-4b9d-9986-bd3c229846c6"
}

variable "azure_client_id" {
  default = "19580e5d-6273-410b-b648-3bb81dc99f74"
}

variable "azure_subscription_id" {
  default = "35d5983a-25eb-4120-ab88-7bcee959eae7"
}

variable "azure_shared_subscription_id" {
  default = "20fc2791-29f0-44d2-9543-88c1a968481b"
}

variable "azure_connectivity_subscription_id" {
  default = "6293f2c2-73c0-4414-8d01-4486958c2b4f"
}

variable "azure_shared_rg_name" {
  default = "content-subscription-rg"
}

variable "kube_context" {
  default = "aks-cobalt-prod-ne-001"
}

variable "k8s_namespace" {
  default = "inception-prod"
}

variable "default_tags" {
  default = {
    MWBilling_CoE         = "FHAIPlatform"
    MWBilling_Department  = "410"
    MWBilling_Team        = "inception"
    MWBilling_Environment = "cogs"
    MWBilling_Product     = "SocialIngestion"
    clientdata            = "yes"
    environment           = "prod"
    Service               = "inception-volume-monitor"
  }
}
