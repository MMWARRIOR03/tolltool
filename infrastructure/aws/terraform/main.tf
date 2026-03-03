# AWS Infrastructure for GPS Toll System
terraform {
  required_version = ">= 1.0"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
  
  backend "s3" {
    # Configure your S3 backend here
    # bucket = "your-terraform-state-bucket"
    # key    = "toll-system/terraform.tfstate"
    # region = "us-east-1"
  }
}

provider "aws" {
  region = var.aws_region
  
  default_tags {
    tags = {
      Project     = "GPS-Toll-System"
      Environment = var.environment
      ManagedBy   = "Terraform"
    }
  }
}

# Data sources
data "aws_availability_zones" "available" {
  state = "available"
}

data "aws_caller_identity" "current" {}

# VPC and Networking
module "vpc" {
  source = "./modules/vpc"
  
  environment         = var.environment
  vpc_cidr           = var.vpc_cidr
  availability_zones = data.aws_availability_zones.available.names
  
  tags = local.common_tags
}

# RDS PostgreSQL with PostGIS
module "database" {
  source = "./modules/rds"
  
  environment             = var.environment
  vpc_id                 = module.vpc.vpc_id
  private_subnet_ids     = module.vpc.private_subnet_ids
  db_instance_class      = var.db_instance_class
  db_allocated_storage   = var.db_allocated_storage
  db_name               = var.db_name
  db_username           = var.db_username
  db_password           = var.db_password
  backup_retention_days = var.backup_retention_days
  
  tags = local.common_tags
}

# ElastiCache Redis
module "redis" {
  source = "./modules/elasticache"
  
  environment        = var.environment
  vpc_id            = module.vpc.vpc_id
  private_subnet_ids = module.vpc.private_subnet_ids
  node_type         = var.redis_node_type
  num_cache_nodes   = var.redis_num_nodes
  
  tags = local.common_tags
}

# Amazon MQ (RabbitMQ)
module "message_queue" {
  source = "./modules/amazonmq"
  
  environment        = var.environment
  vpc_id            = module.vpc.vpc_id
  private_subnet_ids = module.vpc.private_subnet_ids
  instance_type     = var.mq_instance_type
  
  tags = local.common_tags
}

# EKS Cluster
module "eks" {
  source = "./modules/eks"
  
  environment        = var.environment
  vpc_id            = module.vpc.vpc_id
  private_subnet_ids = module.vpc.private_subnet_ids
  public_subnet_ids  = module.vpc.public_subnet_ids
  cluster_version   = var.eks_cluster_version
  node_groups       = var.eks_node_groups
  
  tags = local.common_tags
}

# Application Load Balancer
module "alb" {
  source = "./modules/alb"
  
  environment       = var.environment
  vpc_id           = module.vpc.vpc_id
  public_subnet_ids = module.vpc.public_subnet_ids
  certificate_arn  = var.ssl_certificate_arn
  
  tags = local.common_tags
}

# S3 Buckets for data storage
module "storage" {
  source = "./modules/s3"
  
  environment = var.environment
  
  tags = local.common_tags
}

# CloudWatch and monitoring
module "monitoring" {
  source = "./modules/monitoring"
  
  environment = var.environment
  eks_cluster_name = module.eks.cluster_name
  
  tags = local.common_tags
}

# Locals
locals {
  common_tags = {
    Project     = "GPS-Toll-System"
    Environment = var.environment
    ManagedBy   = "Terraform"
  }
}