variable "azure_location" {
  default = "northeurope"
}

variable "azure_environment" {
  default = "dev"
}

variable "azure_subscription_org" {
  default = "Meltwater"
}

variable "azure_content_subscription_main_workspace" {
  default = "TFS-Inception-main-dev-azure"
}

variable "azure_tenant_id" {
  default = "4ecd6548-e33b-4b9d-9986-bd3c229846c6"
}

variable "azure_client_id" {
  default = "85b19c6d-aeed-4fb8-bc2c-6024840c7883"
}

variable "azure_subscription_id" {
  default = "678e186f-0e38-4be8-b7f0-09a41eca95d6"
}

variable "azure_shared_subscription_id" {
  default = "6c773f4d-9a4a-482f-8174-e7571ac7279a"
}

variable "azure_connectivity_subscription_id" {
  default = "6293f2c2-73c0-4414-8d01-4486958c2b4f"
}

variable "azure_shared_rg_name" {
  default = "content-subscription-rg"
}

variable "kube_context" {
  default = "aks-indium-dev-ne-001"
}

variable "k8s_namespace" {
  default = "inception-dev"
}

variable "default_tags" {
  default = {
    MWBilling_CoE         = "FHAIPlatform"
    MWBilling_Department  = "410"
    MWBilling_Team        = "inception"
    MWBilling_Environment = "opex"
    MWBilling_Product     = "SocialIngestion"
    clientdata            = "yes"
    environment           = "dev"
    Service               = "inception-volume-monitor"
  }
}
