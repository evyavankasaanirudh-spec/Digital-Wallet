FROM eclipse-temurin:21-jdk AS build

WORKDIR /app

COPY src/ ./src/

RUN mkdir build && javac --release 21 -encoding UTF-8 -d build src/*.java

FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=build /app/build ./build
COPY web/ ./web/

ENV PORT=10000

EXPOSE 10000

CMD ["java", "-cp", "build", "Main"]