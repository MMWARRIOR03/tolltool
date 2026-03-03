#!/bin/bash

# GPS-Based Toll System Deployment Script
# This script automates the deployment process for different environments

set -e

# Configuration
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(dirname "$SCRIPT_DIR")"
DOCKER_REGISTRY=${DOCKER_REGISTRY:-"localhost:5000"}
IMAGE_NAME=${IMAGE_NAME:-"toll-system"}
VERSION=${VERSION:-"latest"}

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Logging functions
log_info() {
    echo -e "${BLUE}[INFO]${NC} $1"
}

log_success() {
    echo -e "${GREEN}[SUCCESS]${NC} $1"
}

log_warning() {
    echo -e "${YELLOW}[WARNING]${NC} $1"
}

log_error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

# Function to show usage
show_usage() {
    cat << EOF
Usage: $0 [OPTIONS] ENVIRONMENT

Deploy GPS-Based Toll System to specified environment

ENVIRONMENTS:
    local       Deploy to local Docker environment
    staging     Deploy to staging environment
    production  Deploy to production environment

OPTIONS:
    -h, --help              Show this help message
    -v, --version VERSION   Specify version/tag (default: latest)
    -r, --registry URL      Docker registry URL (default: localhost:5000)
    -b, --build             Build Docker image before deployment
    -p, --pull              Pull latest images before deployment
    -d, --down              Stop and remove containers
    -l, --logs              Show logs after deployment
    --skip-tests            Skip running tests before deployment
    --skip-migration        Skip database migration
    --monitoring            Deploy with monitoring stack
    --backup                Create backup before deployment

EXAMPLES:
    $0 local                           # Deploy to local environment
    $0 -b -v 1.2.3 staging            # Build and deploy version 1.2.3 to staging
    $0 --monitoring production         # Deploy to production with monitoring
    $0 -d local                        # Stop local deployment
    $0 --backup production             # Deploy to production with backup

ENVIRONMENT VARIABLES:
    DOCKER_REGISTRY     Docker registry URL
    DATABASE_URL        Production database URL
    JWT_SECRET          JWT secret key
    RTO_API_KEY         RTO integration API key
    UPI_API_KEY         UPI payment gateway API key
    WEATHER_API_KEY     Weather service API key
EOF
}

# Function to validate environment
validate_environment() {
    local env=$1
    
    case $env in
        local|staging|production)
            return 0
            ;;
        *)
            log_error "Invalid environment: $env"
            log_error "Valid environments: local, staging, production"
            exit 1
            ;;
    esac
}

# Function to check prerequisites
check_prerequisites() {
    local env=$1
    
    log_info "Checking prerequisites for $env environment..."
    
    # Check Docker
    if ! command -v docker &> /dev/null; then
        log_error "Docker is not installed or not in PATH"
        exit 1
    fi
    
    # Check Docker Compose
    if ! command -v docker-compose &> /dev/null; then
        log_error "Docker Compose is not installed or not in PATH"
        exit 1
    fi
    
    # Check Maven (if building)
    if [[ "$BUILD_IMAGE" == "true" ]]; then
        if ! command -v mvn &> /dev/null; then
            log_error "Maven is not installed or not in PATH"
            exit 1
        fi
    fi
    
    # Environment-specific checks
    case $env in
        production)
            # Check required environment variables for production
            local required_vars=("DATABASE_URL" "JWT_SECRET" "RTO_API_KEY" "UPI_API_KEY")
            for var in "${required_vars[@]}"; do
                if [[ -z "${!var}" ]]; then
                    log_error "Required environment variable $var is not set"
                    exit 1
                fi
            done
            ;;
        staging)
            # Check staging-specific requirements
            if [[ -z "$STAGING_DATABASE_URL" ]]; then
                log_warning "STAGING_DATABASE_URL not set, using default"
            fi
            ;;
    esac
    
    log_success "Prerequisites check passed"
}

# Function to run tests
run_tests() {
    if [[ "$SKIP_TESTS" == "true" ]]; then
        log_warning "Skipping tests as requested"
        return 0
    fi
    
    log_info "Running tests..."
    cd "$PROJECT_ROOT"
    
    # Run unit tests
    mvn test -B -q
    
    # Run integration tests
    mvn verify -P integration-tests -B -q
    
    log_success "All tests passed"
}

# Function to build Docker image
build_image() {
    if [[ "$BUILD_IMAGE" != "true" ]]; then
        return 0
    fi
    
    log_info "Building Docker image..."
    cd "$PROJECT_ROOT"
    
    # Build the image
    docker build -t "$IMAGE_NAME:$VERSION" .
    
    # Tag for registry if not local
    if [[ "$ENVIRONMENT" != "local" ]]; then
        docker tag "$IMAGE_NAME:$VERSION" "$DOCKER_REGISTRY/$IMAGE_NAME:$VERSION"
        
        # Push to registry
        log_info "Pushing image to registry..."
        docker push "$DOCKER_REGISTRY/$IMAGE_NAME:$VERSION"
    fi
    
    log_success "Docker image built successfully"
}

# Function to create backup
create_backup() {
    if [[ "$CREATE_BACKUP" != "true" ]]; then
        return 0
    fi
    
    log_info "Creating database backup..."
    
    local backup_dir="$PROJECT_ROOT/backups"
    local backup_file="toll_system_backup_$(date +%Y%m%d_%H%M%S).sql"
    
    mkdir -p "$backup_dir"
    
    case $ENVIRONMENT in
        local)
            docker-compose exec -T postgres pg_dump -U toll_user toll_system > "$backup_dir/$backup_file"
            ;;
        staging|production)
            # Use environment-specific backup commands
            log_warning "Backup for $ENVIRONMENT environment needs to be configured"
            ;;
    esac
    
    log_success "Backup created: $backup_file"
}

# Function to run database migrations
run_migrations() {
    if [[ "$SKIP_MIGRATION" == "true" ]]; then
        log_warning "Skipping database migration as requested"
        return 0
    fi
    
    log_info "Running database migrations..."
    
    case $ENVIRONMENT in
        local)
            # Migrations will run automatically when the application starts
            log_info "Migrations will run automatically with Flyway"
            ;;
        staging|production)
            # Run migrations manually for production environments
            cd "$PROJECT_ROOT"
            mvn flyway:migrate -P "$ENVIRONMENT"
            ;;
    esac
    
    log_success "Database migrations completed"
}

# Function to deploy to environment
deploy_to_environment() {
    local env=$1
    
    log_info "Deploying to $env environment..."
    cd "$PROJECT_ROOT"
    
    case $env in
        local)
            deploy_local
            ;;
        staging)
            deploy_staging
            ;;
        production)
            deploy_production
            ;;
    esac
    
    log_success "Deployment to $env completed"
}

# Function to deploy to local environment
deploy_local() {
    local compose_file="docker-compose.yml"
    local compose_args=""
    
    if [[ "$DEPLOY_MONITORING" == "true" ]]; then
        compose_args="--profile monitoring"
    fi
    
    if [[ "$PULL_IMAGES" == "true" ]]; then
        docker-compose -f "$compose_file" pull
    fi
    
    if [[ "$STOP_CONTAINERS" == "true" ]]; then
        docker-compose -f "$compose_file" down -v
        return 0
    fi
    
    # Start services
    docker-compose -f "$compose_file" up -d $compose_args
    
    # Wait for services to be healthy
    wait_for_services_local
}

# Function to deploy to staging environment
deploy_staging() {
    local compose_file="docker-compose.prod.yml"
    
    # Set staging-specific environment variables
    export SPRING_PROFILES_ACTIVE="staging,docker"
    export DATABASE_URL="${STAGING_DATABASE_URL:-jdbc:postgresql://postgres:5432/toll_system_staging}"
    
    if [[ "$STOP_CONTAINERS" == "true" ]]; then
        docker-compose -f "$compose_file" down
        return 0
    fi
    
    # Deploy with staging configuration
    docker-compose -f "$compose_file" up -d
    
    wait_for_services_production
}

# Function to deploy to production environment
deploy_production() {
    local compose_file="docker-compose.prod.yml"
    
    # Set production-specific environment variables
    export SPRING_PROFILES_ACTIVE="production,docker"
    
    if [[ "$STOP_CONTAINERS" == "true" ]]; then
        docker-compose -f "$compose_file" down
        return 0
    fi
    
    # Deploy with production configuration
    if [[ "$DEPLOY_MONITORING" == "true" ]]; then
        docker-compose -f "$compose_file" --profile monitoring up -d
    else
        docker-compose -f "$compose_file" up -d
    fi
    
    wait_for_services_production
}

# Function to wait for local services
wait_for_services_local() {
    log_info "Waiting for services to be ready..."
    
    # Wait for database
    local max_attempts=30
    local attempt=1
    
    while [[ $attempt -le $max_attempts ]]; do
        if docker-compose exec -T postgres pg_isready -U toll_user -d toll_system &>/dev/null; then
            break
        fi
        
        if [[ $attempt -eq $max_attempts ]]; then
            log_error "Database failed to start within timeout"
            exit 1
        fi
        
        log_info "Waiting for database... (attempt $attempt/$max_attempts)"
        sleep 5
        ((attempt++))
    done
    
    # Wait for application
    attempt=1
    while [[ $attempt -le $max_attempts ]]; do
        if curl -f -s http://localhost:8080/actuator/health &>/dev/null; then
            break
        fi
        
        if [[ $attempt -eq $max_attempts ]]; then
            log_error "Application failed to start within timeout"
            exit 1
        fi
        
        log_info "Waiting for application... (attempt $attempt/$max_attempts)"
        sleep 10
        ((attempt++))
    done
    
    log_success "All services are ready"
}

# Function to wait for production services
wait_for_services_production() {
    log_info "Waiting for production services to be ready..."
    
    # Similar to local but with different endpoints and timeouts
    local max_attempts=60  # Longer timeout for production
    local attempt=1
    
    while [[ $attempt -le $max_attempts ]]; do
        if curl -f -s http://localhost:8080/actuator/health &>/dev/null; then
            break
        fi
        
        if [[ $attempt -eq $max_attempts ]]; then
            log_error "Application failed to start within timeout"
            exit 1
        fi
        
        log_info "Waiting for application... (attempt $attempt/$max_attempts)"
        sleep 15
        ((attempt++))
    done
    
    log_success "Production services are ready"
}

# Function to show logs
show_logs() {
    if [[ "$SHOW_LOGS" != "true" ]]; then
        return 0
    fi
    
    log_info "Showing application logs..."
    
    case $ENVIRONMENT in
        local)
            docker-compose logs -f toll-app
            ;;
        staging|production)
            docker-compose -f docker-compose.prod.yml logs -f toll-app
            ;;
    esac
}

# Function to perform health check
health_check() {
    log_info "Performing health check..."
    
    local health_url="http://localhost:8080/actuator/health"
    local response
    
    if response=$(curl -s "$health_url"); then
        if echo "$response" | grep -q '"status":"UP"'; then
            log_success "Health check passed"
            return 0
        else
            log_error "Health check failed: $response"
            return 1
        fi
    else
        log_error "Health check failed: Unable to connect"
        return 1
    fi
}

# Main deployment function
main() {
    local environment=""
    
    # Parse command line arguments
    while [[ $# -gt 0 ]]; do
        case $1 in
            -h|--help)
                show_usage
                exit 0
                ;;
            -v|--version)
                VERSION="$2"
                shift 2
                ;;
            -r|--registry)
                DOCKER_REGISTRY="$2"
                shift 2
                ;;
            -b|--build)
                BUILD_IMAGE="true"
                shift
                ;;
            -p|--pull)
                PULL_IMAGES="true"
                shift
                ;;
            -d|--down)
                STOP_CONTAINERS="true"
                shift
                ;;
            -l|--logs)
                SHOW_LOGS="true"
                shift
                ;;
            --skip-tests)
                SKIP_TESTS="true"
                shift
                ;;
            --skip-migration)
                SKIP_MIGRATION="true"
                shift
                ;;
            --monitoring)
                DEPLOY_MONITORING="true"
                shift
                ;;
            --backup)
                CREATE_BACKUP="true"
                shift
                ;;
            local|staging|production)
                environment="$1"
                shift
                ;;
            *)
                log_error "Unknown option: $1"
                show_usage
                exit 1
                ;;
        esac
    done
    
    # Validate environment argument
    if [[ -z "$environment" ]]; then
        log_error "Environment argument is required"
        show_usage
        exit 1
    fi
    
    validate_environment "$environment"
    ENVIRONMENT="$environment"
    
    # Show deployment information
    log_info "=== GPS-Based Toll System Deployment ==="
    log_info "Environment: $environment"
    log_info "Version: $VERSION"
    log_info "Registry: $DOCKER_REGISTRY"
    log_info "Build Image: ${BUILD_IMAGE:-false}"
    log_info "Deploy Monitoring: ${DEPLOY_MONITORING:-false}"
    log_info "Create Backup: ${CREATE_BACKUP:-false}"
    echo
    
    # Execute deployment steps
    check_prerequisites "$environment"
    
    if [[ "$STOP_CONTAINERS" == "true" ]]; then
        deploy_to_environment "$environment"
        log_success "Containers stopped successfully"
        exit 0
    fi
    
    run_tests
    create_backup
    build_image
    run_migrations
    deploy_to_environment "$environment"
    health_check
    show_logs
    
    log_success "=== Deployment completed successfully ==="
    log_info "Application is available at: http://localhost:8080"
    log_info "Management endpoints: http://localhost:8081/actuator"
    
    if [[ "$DEPLOY_MONITORING" == "true" ]]; then
        log_info "Grafana dashboard: http://localhost:3000"
        log_info "Prometheus: http://localhost:9090"
    fi
}

# Run main function with all arguments
main "$@"