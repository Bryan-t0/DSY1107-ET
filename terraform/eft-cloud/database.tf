resource "random_password" "db" {
  length  = 28
  special = false
}
resource "random_password" "rabbit" {
  length  = 28
  special = false
}
resource "random_password" "cookie" {
  length  = 32
  special = false
}
resource "aws_db_subnet_group" "db" {
  name       = "${local.name}-db"
  subnet_ids = local.subnet_ids
}
resource "aws_db_instance" "db" {
  identifier             = "${local.name}-mysql"
  engine                 = "mysql"
  instance_class         = "db.t3.micro"
  allocated_storage      = 20
  storage_type           = "gp3"
  storage_encrypted      = true
  db_name                = "pedidos360"
  username               = "eftadmin"
  password               = random_password.db.result
  db_subnet_group_name   = aws_db_subnet_group.db.name
  vpc_security_group_ids = [aws_security_group.db.id]
  publicly_accessible    = false
  backup_retention_period = 1
  skip_final_snapshot    = true
  deletion_protection    = false
}
