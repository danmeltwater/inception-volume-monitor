# DB password Secret — written by Terraform from the KV-decrypted value.
# Mirrors unified-fetcher's naming: secret "inception-volume-monitor" key "db-pwd".
resource "kubernetes_secret_v1" "inception_volume_monitor_db" {
  metadata {
    name      = "inception-volume-monitor"
    namespace = var.k8s_namespace
  }

  type = "Opaque"

  data = {
    "db-pwd" = data.azurerm_key_vault_encrypted_value.database_password.decoded_plain_text_value
  }
}

# Application secrets (Meltwater API key, Slack webhook) — populated out-of-band
# until a proper Meltwater Vault-backed module exists for non-databus secrets.
#
# TODO(human): After the workspace is bootstrapped, replace the REPLACE_ME values
# either by:
#   1. `kubectl -n <ns> create secret generic inception-volume-monitor-auth ...`,
#      then re-running `terraform apply` (lifecycle.ignore_changes keeps it stable), OR
#   2. extending this resource once a `meltwater/vault-k8s-secret/kubernetes`-style
#      module lands.
resource "kubernetes_secret_v1" "inception_volume_monitor_auth" {
  metadata {
    name      = "inception-volume-monitor-auth"
    namespace = var.k8s_namespace
  }

  type = "Opaque"

  data = {
    "meltwater-api-key" = "REPLACE_ME"
    "slack-webhook-url" = "REPLACE_ME"
  }

  lifecycle {
    ignore_changes = [data]
  }
}
