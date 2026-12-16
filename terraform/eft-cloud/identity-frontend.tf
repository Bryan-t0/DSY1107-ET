resource "aws_amplify_app" "frontend" {
  name     = local.name
  platform = "WEB"
}
resource "aws_amplify_branch" "main" {
  app_id      = aws_amplify_app.frontend.id
  branch_name = "main"
  stage       = "PRODUCTION"
}
locals {
  frontend_origin = "https://${aws_amplify_branch.main.branch_name}.${aws_amplify_app.frontend.default_domain}"
  callback_url    = "${local.frontend_origin}/"
  issuer          = "https://cognito-idp.${var.aws_region}.amazonaws.com/${aws_cognito_user_pool.pool.id}"
  cognito_domain  = "https://${aws_cognito_user_pool_domain.hosted.domain}.auth.${var.aws_region}.amazoncognito.com"
}
resource "aws_cognito_user_pool" "pool" {
  name                     = local.name
  username_attributes      = ["email"]
  auto_verified_attributes = ["email"]
  admin_create_user_config {
    allow_admin_create_user_only = true
  }
  password_policy {
    minimum_length    = 12
    require_lowercase = true
    require_uppercase = true
    require_numbers   = true
    require_symbols   = true
  }
}
resource "aws_cognito_user_pool_domain" "hosted" {
  domain                = local.name
  user_pool_id          = aws_cognito_user_pool.pool.id
  managed_login_version = 1
}
resource "aws_cognito_user_pool_client" "spa" {
  name                                 = "pedidos360-angular"
  user_pool_id                         = aws_cognito_user_pool.pool.id
  generate_secret                      = false
  allowed_oauth_flows_user_pool_client = true
  allowed_oauth_flows                  = ["code"]
  allowed_oauth_scopes                 = ["openid", "email", "profile"]
  supported_identity_providers         = ["COGNITO"]
  callback_urls                        = [local.callback_url]
  logout_urls                          = [local.callback_url]
  explicit_auth_flows                  = ["ALLOW_USER_SRP_AUTH", "ALLOW_REFRESH_TOKEN_AUTH"]
  prevent_user_existence_errors        = "ENABLED"
}
resource "aws_cognito_user_group" "roles" {
  for_each     = toset(["SOLICITANTE", "APROBADOR"])
  name         = each.value
  user_pool_id = aws_cognito_user_pool.pool.id
}
