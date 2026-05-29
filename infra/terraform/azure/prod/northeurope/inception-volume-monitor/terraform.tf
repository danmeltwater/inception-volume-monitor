terraform {
  cloud {
    organization = "meltwater"
    workspaces {
      name = "TFS-Inception-volume-monitor-prod-azure"
    }
  }
}

data "terraform_remote_state" "main" {
  backend = "remote"

  config = {
    organization = "meltwater"
    workspaces = {
      name = "TFS-Inception-main-prod-azure"
    }
  }
}

data "external" "env" {
  program = ["../../../modules/env.sh"]
}
