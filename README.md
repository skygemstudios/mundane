# Mundane

Local web app that turns Java/Spring and React projects into running Docker containers through
**pipelines of reusable, versioned templates**.

```
Pipeline ─ Step ─ Template version ─ Engine
                         └ Step Run (smallest unit of work)
```

## Run

```bash
./mvnw package                 # builds the React UI into the jar and runs the tests
java -jar target/mundane-0.0.1-SNAPSHOT.jar
# open http://localhost:7070
```

Development: `./mvnw spring-boot:run -DskipFrontend=true` (API on :7070) and `cd frontend && npm run dev` (UI on :5180).

Data (templates, pipelines, run history) lives in `~/.easy-docker` (`mundane.data-dir`).

## Engines

| Engine | Does |
|---|---|
| `command@1` | runs a shell script (bash -n checked, timeout, cancel) |
| `file@1` | writes a file after a format check (Dockerfile, compose, YAML, JSON, nginx) |
| `docker-build@1` | `docker build`, verifies the image exists |
| `docker-run@1` | `docker run`, verifies the container stays up |
| `compose@1` | `docker compose up/down/...`, verifies services are running |
| `check@1` | HTTP or container health check with retries |

A new engine = one class implementing `engine.spi.TemplateEngine`; the API and the UI pick it up from its descriptor.

## Built-ins

Templates for Maven/Gradle/npm builds, Spring and React Dockerfiles, nginx, `.dockerignore`, compose (with optional
Postgres/MySQL/Mongo/Redis/RabbitMQ/Kafka), Docker build/run, compose up/down, Spring Buildpacks and HTTP checks -
plus the pipelines `spring-to-docker`, `react-to-docker` and `full-stack-compose`. Try them on `samples/`.
