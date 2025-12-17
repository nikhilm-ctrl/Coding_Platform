# GLR Coding Platform

A robust coding platform built with Java Spring Boot, integrating with Judge0 API for code execution.

## Features

### Phase 1: Problem Service ✅
- Get problem by ID
- List problems with pagination, filtering, and sorting
- Create problem (Admin)
- Get supported programming languages from Judge0

## Technology Stack

- **Java 17**
- **Spring Boot 3.2.0**
- **PostgreSQL** - Database
- **JPA/Hibernate** - ORM
- **MapStruct** - DTO Mapping
- **Lombok** - Boilerplate reduction
- **WebFlux** - Reactive HTTP client for Judge0 API
- **Bean Validation** - Request validation

## Project Structure

```
src/main/java/com/glr/codingplatform/
├── config/              # Configuration classes
├── controller/          # REST Controllers
├── dto/                 # Data Transfer Objects
├── entity/              # JPA Entities
├── enums/               # Enumerations
├── exception/           # Exception Handling
├── repository/          # JPA Repositories
└── service/             # Business Logic Services
```

See [PROJECT_STRUCTURE.md](PROJECT_STRUCTURE.md) for detailed structure.

## Setup Instructions

### Prerequisites
- Java 17+
- Maven 3.6+
- PostgreSQL 12+
- Judge0 instance running (or use public API)

### Database Setup

1. Create PostgreSQL database:
```sql
CREATE DATABASE coding_platform;
```

2. Update `application.yml` with your database credentials:
```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/coding_platform
    username: your_username
    password: your_password
```

### Judge0 Configuration

Update `application.yml` with Judge0 API details:
```yaml
judge0:
  api:
    base-url: http://localhost:2358  # Or your Judge0 instance URL
    rapidapi-key: your_key_if_using_rapidapi  # Optional
```

### Running the Application

```bash
mvn clean install
mvn spring-boot:run
```

The application will start on `http://localhost:8080`

## API Endpoints

### Problem Service

#### Get Problem by ID
```
GET /api/v1/problems/{id}
```

#### List Problems
```
GET /api/v1/problems?page=0&size=10&sortBy=createdAt&sortDir=desc&difficulty=EASY&search=array
```

Query Parameters:
- `page` - Page number (default: 0)
- `size` - Page size (default: 10, max: 100)
- `sortBy` - Sort field (title, difficulty, created_at)
- `sortDir` - Sort direction (asc, desc)
- `difficulty` - Filter by difficulty (EASY, MEDIUM, HARD)
- `search` - Search in title and description

#### Create Problem (with multiple test cases)
```
POST /api/v1/problems
Content-Type: application/json

{
  "title": "Two Sum",
  "description": "Given an array of integers, return indices...",
  "difficulty": "EASY",
  "test_cases": {
    "test_cases": [
      {
        "input": "nums = [2,7,11,15]\ntarget = 9",
        "expected_output": "[0,1]",
        "description": "Basic test case"
      },
      {
        "input": "nums = [3,2,4]\ntarget = 6",
        "expected_output": "[1,2]"
      }
    ]
  },
  "constraints": "2 <= nums.length <= 10^4",
  "example_input": "[2,7,11,15]\n9",
  "example_output": "[0,1]"
}
```

**Note**: Test cases are validated before insertion:
- At least one test case required
- Each test case must have non-blank `input` and `expected_output`
- JSON structure validation

#### Get Supported Languages
```
GET /api/v1/problems/languages
```

## Advanced Concepts Used

1. **Clean Architecture** - Separation of concerns with flat folder structure
2. **DTO Pattern** - Data Transfer Objects for request/response mapping
3. **Exception Handling** - Global exception handler with custom exceptions
4. **Multi-level Validation** - Bean validation + Business validation + Pre-insertion checks
5. **Test Cases Management** - Multiple test cases with comprehensive validation
6. **Pagination** - Spring Data pagination with custom responses
7. **Auditing** - JPA auditing for createdAt/updatedAt
8. **Reactive Programming** - WebFlux for async Judge0 API calls
9. **Configuration Properties** - Type-safe configuration binding
10. **Custom Query Methods** - JPA queries with filters and search
11. **Response Wrapping** - Consistent API response format
12. **JSON Processing** - Jackson ObjectMapper for test cases serialization

## Next Phases

- Phase 2: Leaderboard Service
- Phase 3: Run Service (Async)
- Phase 4: Submit Service (Async with SQS)

## License

MIT

