# GPS-Based Dynamic Toll Collection System

A modern, real-time toll collection system that uses GPS tracking to calculate distance-based tolls without traditional toll booths. The system supports dynamic pricing, fraud detection, and seamless payment processing.

## Features

- **Real-time GPS Tracking**: Continuous vehicle tracking with ESP32 + GPS modules
- **Dynamic Pricing**: Traffic, time, and weather-based toll adjustments
- **Fraud Detection**: Advanced algorithms to detect GPS spoofing and route manipulation
- **Event-Driven Architecture**: RabbitMQ-based messaging for scalable processing
- **Real-time Dashboard**: WebSocket-enabled admin dashboard for monitoring
- **Mobile App Support**: REST APIs for mobile applications
- **Spatial Data Support**: PostGIS integration for geofencing and route calculations

## Technology Stack

- **Backend**: Spring Boot 3.5.6, Java 17
- **Database**: PostgreSQL with PostGIS extension
- **Cache**: Redis for high-performance data access
- **Message Queue**: RabbitMQ for event-driven communication
- **Security**: Spring Security with JWT authentication
- **Monitoring**: Micrometer with Prometheus integration

## Prerequisites

- Java 17 or higher
- Maven 3.6+
- Docker and Docker Compose
- Git

## Quick Start

### 1. Clone the Repository

```bash
git clone <repository-url>
cd gps-toll-system
```

### 2. Start Infrastructure Services

```bash
# Start PostgreSQL, Redis, and RabbitMQ
docker-compose up -d postgres redis rabbitmq

# Wait for services to be healthy
docker-compose ps
```

### 3. Build and Run the Application

```bash
# Build the application
mvn clean compile

# Run the application
mvn spring-boot:run
```

### 4. Verify Setup

- **Application**: http://localhost:8080/actuator/health
- **RabbitMQ Management**: http://localhost:15672 (guest/guest)
- **Database**: Connect to localhost:5432 with toll_user/toll_password

## Development Setup

### Database Setup

The application uses Flyway for database migrations. The schema will be automatically created when the application starts.

Sample data includes:
- Test toll zones (Mumbai-Pune, Delhi-Gurgaon expressways)
- Pricing rules for peak hours and traffic conditions
- Sample vehicles and user accounts

### Configuration

Key configuration properties in `application.properties`:

```properties
# Database
spring.datasource.url=jdbc:postgresql://localhost:5432/toll_system
spring.datasource.username=toll_user
spring.datasource.password=toll_password

# Redis
spring.data.redis.host=localhost
spring.data.redis.port=6379

# RabbitMQ
spring.rabbitmq.host=localhost
spring.rabbitmq.port=5672

# GPS Processing
app.gps.accuracy-threshold=10.0
app.gps.max-speed-threshold=200.0
app.gps.teleportation-threshold=50.0

# Security
app.jwt.secret=mySecretKey123456789012345678901234567890
app.jwt.expiration=86400000
```

### Message Queues

The system uses several RabbitMQ exchanges and queues:

- **toll.system.exchange**: Main exchange for GPS and toll events
- **fraud.detection.exchange**: Fraud detection events
- **payment.exchange**: Payment processing events
- **notification.exchange**: User notifications

### API Endpoints

Key API endpoints:

- `POST /api/gps/location` - GPS location updates from vehicles
- `GET /api/toll/calculate` - Calculate toll for a route
- `POST /api/payment/process` - Process toll payments
- `GET /api/dashboard/vehicles` - Real-time vehicle tracking
- `GET /api/reports/transactions` - Transaction reports

## Testing

```bash
# Run unit tests
mvn test

# Run integration tests with TestContainers
mvn verify

# Run specific test class
mvn test -Dtest=GPSProcessingServiceTest
```

## Monitoring

### Health Checks

- Application health: http://localhost:8080/actuator/health
- Metrics: http://localhost:8080/actuator/metrics
- Prometheus metrics: http://localhost:8080/actuator/prometheus

### Optional Monitoring Stack

Start Prometheus and Grafana for advanced monitoring:

```bash
docker-compose --profile monitoring up -d
```

- Prometheus: http://localhost:9090
- Grafana: http://localhost:3000 (admin/admin)

## Architecture

The system follows a microservices-inspired architecture with clear separation of concerns:

```
┌─────────────────┐    ┌─────────────────┐    ┌─────────────────┐
│   ESP32 + GPS   │───▶│   API Gateway   │───▶│  Core Services  │
└─────────────────┘    └─────────────────┘    └─────────────────┘
                                                       │
                       ┌─────────────────┐    ┌─────────────────┐
                       │   Message Bus   │◀───│  Event Handlers │
                       │   (RabbitMQ)    │    └─────────────────┘
                       └─────────────────┘
                                │
                       ┌─────────────────┐    ┌─────────────────┐
                       │   Data Layer    │    │   Cache Layer   │
                       │  (PostgreSQL)   │    │    (Redis)      │
                       └─────────────────┘    └─────────────────┘
```

## Contributing

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Add tests for new functionality
5. Run the test suite
6. Submit a pull request

## License

This project is licensed under the MIT License - see the LICENSE file for details.

## Support

For questions and support, please open an issue in the GitHub repository.