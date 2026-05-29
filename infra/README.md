# inception-volume-monitor — Infrastructure

Production-grade Azure infra for the volume-monitor backend, modelled on
[`unified-fetcher`](https://github.com/meltwater/unified-fetcher)'s layout.

## Layout

```
infra/
├── k8s/
│   ├── inception-dev/azure/       # rendered for aks-indium-dev-ne-001
│   └── inception-prod/azure/      # rendered for aks-cobalt-prod-ne-001
└── terraform/
    └── azure/
        ├── modules/env.sh         # detects GitHub Actions context for kube provider
        ├── dev/northeurope/inception-volume-monitor/
        └── prod/northeurope/inception-volume-monitor/
```

## Terraform

Backend: Terraform Cloud, organisation `meltwater`.

| Env  | Workspace                                       | Cluster                  |
| ---- | ----------------------------------------------- | ------------------------ |
| dev  | `TFS-Inception-volume-monitor-dev-azure`        | `aks-indium-dev-ne-001`  |
| prod | `TFS-Inception-volume-monitor-prod-azure`       | `aks-cobalt-prod-ne-001` |

Both workspaces depend on `TFS-Inception-main-{env}-azure` for shared subnet /
KV / monitor action group lookup via `tfe_outputs`.

Run locally:

```sh
cd infra/terraform/azure/prod/northeurope/inception-volume-monitor
terraform init
terraform plan
```

Both env directories must pass `terraform fmt -recursive` and `terraform validate`.

### What it provisions

* `azurerm_postgresql_flexible_server` `csubs-psql-ivm-{env}-ne`
  (PG 16, `GP_Standard_D2ds_v5`, 32 GB, 7-day backup).
* Private endpoint via `meltwater/private-endpoint-with-dns/azurerm` v4.0.2.
* Dev: 0 replicas. Prod: 1 read-only replica via `for_each` over `local.replica_count`.
* `kubernetes_secret_v1`s:
  * `inception-volume-monitor` (key `db-pwd`) — written from the KV-decrypted password.
  * `inception-volume-monitor-auth` (keys `meltwater-api-key`, `slack-webhook-url`)
    — stubbed; populate out-of-band, `lifecycle.ignore_changes = [data]`.

## Kubernetes

```sh
kubectl --context aks-cobalt-prod-ne-001 -n inception-prod \
  apply -f infra/k8s/inception-prod/azure/

kubectl --context aks-indium-dev-ne-001 -n inception-dev \
  apply -f infra/k8s/inception-dev/azure/
```

Hosts (internal nginx ingress, cert-manager `letsencrypt`):

| Env  | URL                                                                  |
| ---- | -------------------------------------------------------------------- |
| dev  | `inception-volume-monitor-dev.k8s-indium.internal.azure.meltwater.io` |
| prod | `inception-volume-monitor.k8s-cobalt.internal.azure.meltwater.io`     |

MCP (`:8081`) and management (`:8082`) are cluster-internal only.

### Validation

```sh
# fmt / validate
terraform -chdir=infra/terraform/azure/dev/northeurope/inception-volume-monitor fmt -recursive
terraform -chdir=infra/terraform/azure/dev/northeurope/inception-volume-monitor validate

# YAML schema check
kubeconform -strict -summary infra/k8s/inception-{dev,prod}/azure/*.yaml
```

## Secrets — source of truth

| Secret                                       | Source                                                   | Provisioned by         |
| -------------------------------------------- | -------------------------------------------------------- | ---------------------- |
| `inception-volume-monitor` / `db-pwd`        | Key Vault `csubs-kv-core-{env}-ne`, key `…-key` (RSA-OAEP) | Terraform              |
| `inception-volume-monitor-auth` / `meltwater-api-key` | Meltwater Vault path `secret/inception/meltwater-api-key` | **Manual** (TODO)      |
| `inception-volume-monitor-auth` / `slack-webhook-url` | Meltwater Vault path `secret/inception/slack-webhook-url` | **Manual** (TODO)      |
| `ghcr-login-secret`                          | Org-level GHCR PAT                                       | Cluster bootstrap      |
| `*-internal-tls`                             | cert-manager + `letsencrypt` ClusterIssuer               | cert-manager           |

## Migration note

The legacy `deploy/k8s/inception-volume-monitor.yaml` was a single-file rough draft
and is **deleted in the same PR that lands this directory**. Anything you used to
deploy from `deploy/` now lives under `infra/k8s/inception-{env}/azure/`.

## Outstanding TODOs

1. Create both TFC workspaces (`TFS-Inception-volume-monitor-{dev,prod}-azure`)
   linked to this repo before first plan.
2. Encrypt a real DB admin password with the Key Vault key per env and replace
   `database-encrypted-password` in `ivm-db.tf` (recipe is in the local block).
3. Populate `inception-volume-monitor-auth` (Meltwater key + Slack webhook).
4. Refresh `OTEL_AGENT_SHA256` in the root `Dockerfile` (placeholder won't validate).
5. Confirm `monitor-collector`'s `@Scheduled` jobs are safe to run on multiple
   replicas — if not, add ShedLock before prod traffic scales beyond 1.
