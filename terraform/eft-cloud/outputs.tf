output "aws_region" {
  value = var.aws_region
}
output "app_public_ip" {
  value = aws_instance.app.public_ip
}
output "app_instance_id" {
  value = aws_instance.app.id
}
output "api_url" {
  value = aws_apigatewayv2_api.http.api_endpoint
}
output "frontend_url" {
  value = local.callback_url
}
output "amplify_app_id" {
  value = aws_amplify_app.frontend.id
}
output "cognito_user_pool_id" {
  value = aws_cognito_user_pool.pool.id
}
output "frontend_config" {
  value = jsonencode({
    apiUrl        = aws_apigatewayv2_api.http.api_endpoint
    reportingUrl  = aws_apigatewayv2_api.http.api_endpoint
    auditUrl      = aws_apigatewayv2_api.http.api_endpoint
    modoLocal     = false
    cognitoDomain = local.cognito_domain
    clientId      = aws_cognito_user_pool_client.spa.id
    redirectUri   = local.callback_url
  })
}
output "cloud_env" {
  sensitive = true
  value = join("\n", [
    "EFT_RDS_HOST=${aws_db_instance.db.address}",
    "EFT_DB_USERNAME=${aws_db_instance.db.username}",
    "EFT_DB_PASSWORD=${random_password.db.result}",
    "EFT_RABBIT_PASSWORD=${random_password.rabbit.result}",
    "EFT_RABBIT_COOKIE=${random_password.cookie.result}",
    "COGNITO_ISSUER=${local.issuer}",
    "COGNITO_CLIENT_ID=${aws_cognito_user_pool_client.spa.id}",
    "CORS_ALLOWED_ORIGINS=${local.frontend_origin}"
  ])
}
