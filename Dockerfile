FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY backend/pom.xml ./backend/pom.xml
COPY backend/src ./backend/src
WORKDIR /app/backend
RUN mvn -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/backend/target/*.jar app.jar
COPY frontend /app/frontend
ENV PORT=8095
ENV FRONTEND_PATH=file:/app/frontend/
EXPOSE 8095
CMD ["java", "-jar", "app.jar"]
