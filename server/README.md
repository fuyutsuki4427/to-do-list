# 留白同步服务

## 本地运行

在 `server/` 目录使用 Go 1.26 执行 `go run ./cmd/server`。默认监听 8080 端口，SQLite 数据保存在 `./data/liubai.db`。可将 `.env.example` 复制为 `.env` 并按需修改。本地运行时，将模板中的 `DB_PATH` 改为 `./data/liubai.db`。指定 `ENV_FILE` 可加载其他配置文件，进程环境变量优先。

运行 `curl http://localhost:8080/api/v1/health` 可检查服务状态。

## 通过 1Panel Compose 部署

1. 将整个 `server/` 目录上传到 Linux x86_64 主机。在该目录执行 `cp .env.example .env`，按需设置注册选项。将 `HOST_PORT` 加入 `.env` 可修改宿主机端口。
2. 在同一目录执行 `sudo install -d -m 0750 -o 10001 -g 10001 data`，让容器进程可以写入 SQLite 数据目录。
3. 在 1Panel 中创建 Compose 编排，使用该目录下的 `docker-compose.yml` 并启动。命令行也可在该目录执行 `docker compose up -d --build`。

服务通过公网访问时，请通过 1Panel 反向代理提供 HTTPS，并用防火墙限制直接访问后端端口。若需按访客 IP 限流，将代理连接后端时使用的源地址范围填入 `TRUSTED_PROXY_CIDRS`。仅填写实际代理的范围，并配置边缘代理覆盖 `X-Forwarded-For` 和 `X-Real-IP`。

## 静态二进制与 systemd

在 `server/` 目录构建并安装 Linux x86_64 二进制。以下命令假设系统尚无 `liubai` 服务用户。

```sh
CGO_ENABLED=0 GOOS=linux GOARCH=amd64 go build -trimpath -ldflags="-s -w" -o liubai-server ./cmd/server
sudo useradd --system --user-group --no-create-home liubai
sudo install -m 0755 liubai-server /usr/local/bin/liubai-server
sudo install -d -m 0750 -o liubai -g liubai /var/lib/liubai
sudo install -d -m 0750 /etc/liubai
sudo install -m 0600 .env.example /etc/liubai/server.env
```

编辑 `/etc/liubai/server.env`，将 `DB_PATH` 设为 `/var/lib/liubai/liubai.db`。将以下内容保存为 `/etc/systemd/system/liubai.service`。

```ini
[Unit]
Description=Liubai sync server
After=network.target

[Service]
User=liubai
Group=liubai
WorkingDirectory=/var/lib/liubai
EnvironmentFile=/etc/liubai/server.env
ExecStart=/usr/local/bin/liubai-server
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

执行 `sudo systemctl daemon-reload` 和 `sudo systemctl enable --now liubai`。可用 `sudo journalctl -u liubai` 查看日志。

## 创建账号后关闭注册

将部署环境中的 `ALLOW_REGISTRATION` 改为 `false`。在 1Panel 重新部署编排，或执行 `docker compose up -d --force-recreate`。使用 systemd 时执行 `sudo systemctl restart liubai`。已创建的账号仍可登录和同步。
