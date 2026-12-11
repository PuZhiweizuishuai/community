# 生产部署示例（Nginx TLS 终止 + SPA 托管）

> 适用：前端 `web/` 构建产物由 Nginx 托管，后端 Spring Boot 监听 8080（仅内网），
> HTTPS 在 Nginx 终止后以 `X-Forwarded-*` 透传给应用。
> 对应《项目整体分析与改进建议》五节「HTTPS 依赖部署约定」。

---

## 1. 拓扑

```
浏览器 ──HTTPS──> Nginx (443)
                   ├── /                 → SPA 静态文件（web/dist，history 路由回退 index.html）
                   ├── /api/            → 127.0.0.1:8080（REST + Session cookie）
                   ├── /ws/             → 127.0.0.1:8080（SockJS / WebSocket，聊天室）
                   ├── /image/ /adUrl/  → 127.0.0.1:8080（后端静态资源与广告跳转）
                   └── /actuator/       → 不暴露（健康检查走回环 9090，见第 5 节）
```

关键点：前端与接口同域，`SESSION` cookie 不需要跨域，`app.cors.allowed-origins` 可以留空或只填自身域名。

---

## 2. 应用侧必需的环境变量

| 变量 | 说明 |
| --- | --- |
| `SPRING_PROFILES_ACTIVE=prod` | 关闭接口文档等开发能力 |
| `MYSQL_USERNAME` / `MYSQL_PASSWORD` | 数据库凭据（禁止沿用 compose 里的默认值） |
| `REDIS_HOST` / `REDIS_PASSWORD` | Redis 连接（生产必须设密码） |
| `JWT_KEY` | ≥ 32 字节随机值，轮换会使所有「记住我」token 失效 |
| `COOKIE_SECURE=true` | HTTPS 部署必须开启，否则 cookie 会被浏览器拒绝或明文回传 |
| `TRUSTED_PROXIES=127.0.0.1,::1` | 只有来自这些地址的 `X-Forwarded-For` 才会被采信 |
| `FRONTEND_BASE_URL=https://your-domain.com` | 找回密码邮件里的链接前缀 |
| `APP_CORS_ALLOWED_ORIGINS=https://your-domain.com` | 同域部署可保持默认；独立域名部署时必填 |
| `MANAGEMENT_PORT` / `MANAGEMENT_ADDRESS` | 健康检查端口与绑定地址，默认 `9090` + `127.0.0.1` |

数据库不需要手工建表：应用启动时 Flyway 会从 `V1` 全量迁移，空库即可。

---

## 3. Nginx 配置示例

```nginx
# /etc/nginx/conf.d/community.conf
map $http_upgrade $connection_upgrade {
    default upgrade;
    ''      close;
}

server {
    listen 80;
    server_name your-domain.com;
    return 301 https://$host$request_uri;
}

server {
    listen 443 ssl http2;
    server_name your-domain.com;

    ssl_certificate     /etc/letsencrypt/live/your-domain.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/your-domain.com/privkey.pem;
    ssl_protocols       TLSv1.2 TLSv1.3;
    ssl_session_cache   shared:SSL:10m;
    ssl_session_timeout 1d;

    # 与 spring.servlet.multipart.max-request-size 保持一致（默认 20MB）
    client_max_body_size 20m;

    # 安全响应头：应用也会下发一份，Nginx 兜底静态资源
    add_header X-Content-Type-Options nosniff always;
    add_header X-Frame-Options SAMEORIGIN always;
    add_header Referrer-Policy strict-origin-when-cross-origin always;

    # SPA 静态文件
    root /var/www/community;
    index index.html;

    location / {
        try_files $uri $uri/ /index.html;
    }

    # 带 hash 的构建产物可长缓存
    location /assets/ {
        expires 1y;
        add_header Cache-Control "public, immutable";
    }
    location = /index.html {
        add_header Cache-Control "no-cache";
    }

    # REST 接口：透传真实协议、客户端 IP 与 Host
    location /api/ {
        proxy_pass         http://127.0.0.1:8080;
        proxy_http_version 1.1;
        proxy_set_header   Host              $host;
        proxy_set_header   X-Real-IP         $remote_addr;
        proxy_set_header   X-Forwarded-For   $proxy_add_x_forwarded_for;
        proxy_set_header   X-Forwarded-Proto $scheme;
        proxy_set_header   X-Forwarded-Host  $host;
        proxy_read_timeout 60s;
    }

    # 后端静态资源与广告跳转
    location /image/ {
        proxy_pass       http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
    location /adUrl {
        proxy_pass       http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    # WebSocket / SockJS：必须显式升级连接
    location /ws/ {
        proxy_pass         http://127.0.0.1:8080;
        proxy_http_version 1.1;
        proxy_set_header   Upgrade           $http_upgrade;
        proxy_set_header   Connection        $connection_upgrade;
        proxy_set_header   Host              $host;
        proxy_set_header   X-Forwarded-For   $proxy_add_x_forwarded_for;
        proxy_set_header   X-Forwarded-Proto $scheme;
        proxy_read_timeout 3600s;
    }

    # 管理端口只绑回环，禁止从公网访问
    location /actuator/ {
        return 404;
    }
}
```

---

## 4. 构建与发布

```bash
# 前端
cd web && npm ci && npm run build          # 产物在 web/dist，同步到 /var/www/community

# 后端
mvn -B -DskipTests clean package           # CI 已跑测试时本地可跳过
java -jar target/community-*.jar
```

`Dockerfile` 与 `docker compose --profile app` 也可直接用；镜像内只暴露 8080，管理端口仅容器回环可用。

---

## 5. 健康检查

- 应用健康端点：`http://127.0.0.1:9090/actuator/health`（仅回环，返回 `{"status":"UP"}`）
- 容器内 HEALTHCHECK 示例：

```dockerfile
HEALTHCHECK --interval=30s --timeout=3s --retries=3 \
  CMD wget -qO- http://127.0.0.1:9090/actuator/health || exit 1
```

- Nginx / 负载均衡无法直接探测该端口时，用 `/api/home`（只读首页接口）作为兜底探针。
- 指标端点 `/actuator/metrics` 同样只在 9090 可用，需要采集时通过 SSH 隧道或同机 agent 访问。

---

## 6. 上线检查清单

- [ ] `COOKIE_SECURE=true`，且证书域名与 `FRONTEND_BASE_URL` 一致
- [ ] `TRUSTED_PROXIES` 只包含 Nginx 地址（否则限流可被伪造 `X-Forwarded-For` 绕过）
- [ ] `JWT_KEY`、数据库 / Redis 密码均由密钥管理系统注入，未写入仓库
- [ ] `APP_CORS_ALLOWED_ORIGINS` 为真实域名，禁止 `*`
- [ ] 9090 管理端口未映射到公网
- [ ] 数据库账号仅授予业务库权限，Flyway 账号具备 DDL 权限
