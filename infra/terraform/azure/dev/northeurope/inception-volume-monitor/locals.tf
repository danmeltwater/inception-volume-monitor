locals {
  is_github_action = length(data.external.env.result["github_actions"]) > 0
}
