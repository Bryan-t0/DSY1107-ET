variable "aws_region" {
  type    = string
  default = "us-east-1"
}
variable "instance_type" {
  type        = string
  default     = "t3.large"
  description = "Nodo del laboratorio (8 GiB), utilizado en el despliegue EFT. Revisar cuotas y capacidad antes de cambiarlo."
}
variable "key_name" {
  type        = string
  default     = "vockey"
  description = "Par de claves EC2 existente en Learner Lab."
}
variable "ssh_cidr" {
  type        = string
  description = "IPv4 publica autorizada del operador en formato /32; no abrir SSH al mundo."
  validation {
    condition     = can(cidrnetmask(var.ssh_cidr)) && endswith(var.ssh_cidr, "/32")
    error_message = "Indica tu IP publica IPv4 seguida de /32."
  }
}
