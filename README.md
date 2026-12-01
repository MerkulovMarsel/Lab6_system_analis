# Lab 6 - Learning Platform

```bash
docker compose up --build
```

UI на **http://localhost:8090**. 

Без докера(Java 21+ Maven PostgreSQL 15):

```bash
mvn -DskipTests package
java -jar target/learning-platform-0.1.0.jar   # UI на http://localhost:8080
```

