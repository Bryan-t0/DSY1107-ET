resource "random_id" "suffix" {
  byte_length = 3
}
locals {
  name = "pedidos360-eft-${random_id.suffix.hex}"
  services = {
    backend = { port = 8080, priority = 10, paths = ["/datos", "/pedidos", "/pedidos/*"] }
    reporting = { port = 8083, priority = 20, paths = ["/reportes/*"] }
    audit = { port = 8084, priority = 30, paths = ["/auditoria/*"] }
  }
}
data "aws_vpc" "default" {
  default = true
}
data "aws_subnets" "default" {
  filter {
    name   = "vpc-id"
    values = [data.aws_vpc.default.id]
  }
  filter {
    name   = "default-for-az"
    values = ["true"]
  }
}
data "aws_subnet" "selected" {
  for_each = toset(data.aws_subnets.default.ids)
  id       = each.key
}
locals {
  by_az = { for subnet in data.aws_subnet.selected : subnet.availability_zone => subnet.id... }
  subnet_ids = slice([for az in sort(keys(local.by_az)) : sort(local.by_az[az])[0]], 0, min(2, length(local.by_az)))
}
resource "aws_security_group" "link" {
  name   = "${local.name}-link"
  vpc_id = data.aws_vpc.default.id
  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}
resource "aws_security_group" "alb" {
  name   = "${local.name}-alb"
  vpc_id = data.aws_vpc.default.id
  ingress {
    from_port       = 80
    to_port         = 80
    protocol        = "tcp"
    security_groups = [aws_security_group.link.id]
  }
  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}
resource "aws_security_group" "app" {
  name   = "${local.name}-app"
  vpc_id = data.aws_vpc.default.id
  ingress {
    from_port   = 22
    to_port     = 22
    protocol    = "tcp"
    cidr_blocks = [var.ssh_cidr]
  }
  dynamic "ingress" {
    for_each = local.services
    content {
      from_port       = ingress.value.port
      to_port         = ingress.value.port
      protocol        = "tcp"
      security_groups = [aws_security_group.alb.id]
    }
  }
  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}
resource "aws_security_group" "db" {
  name   = "${local.name}-db"
  vpc_id = data.aws_vpc.default.id
  ingress {
    from_port       = 3306
    to_port         = 3306
    protocol        = "tcp"
    security_groups = [aws_security_group.app.id]
  }
}
