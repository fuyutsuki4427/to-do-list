FROM golang:1.26-alpine AS build
WORKDIR /src
COPY go.mod go.sum ./
RUN go mod download
COPY cmd ./cmd
COPY internal ./internal
RUN CGO_ENABLED=0 GOOS=linux GOARCH=amd64 go build -trimpath -ldflags="-s -w" -o /out/liubai-server ./cmd/server

FROM alpine:3.21
RUN addgroup -S -g 10001 liubai \
    && adduser -S -D -H -u 10001 -G liubai liubai \
    && mkdir /data && chown 10001:10001 /data
COPY --from=build /out/liubai-server /usr/local/bin/liubai-server
ENV LISTEN_ADDR=:8080 DB_PATH=/data/liubai.db
USER 10001:10001
EXPOSE 8080
VOLUME ["/data"]
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD wget -q -O /dev/null "http://localhost:${LISTEN_ADDR##*:}/api/v1/health" || exit 1
ENTRYPOINT ["/usr/local/bin/liubai-server"]
