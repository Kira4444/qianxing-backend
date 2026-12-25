# 千星研究所 · 后端

[前端仓库](https://github.com/Kira4444/qianxing-frontend) · [Compose 配置](compose.yaml) · [Java 镜像](Dockerfile) · [数据库脚本](sql)

千星研究所的若依后端负责问卷配置、答题计分、报告生成、专属领取链接校验和运营权限管理。开发环境使用 JDK 17、MySQL 8.4 和 Redis 7.2。前端在宿主机独立运行。

## 选择开发方式

| 使用场景 | Java 在哪里运行 | 需要准备 |
| --- | --- | --- |
| 快速体验或前端联调 | Compose 的 api 容器 | Docker Compose v2，Linux 容器 |
| 后端开发、断点调试 | IDEA 或本机命令行 | Docker Compose v2、JDK 17、Maven 3.9 |

两种方式共用开发数据库和 Redis。**同一时间只启动一个 Java 实例**，Docker API 使用本机 18080 端口，容器内仍为 8080。IDEA 联调时请将 server.port 设为 18080。

## 第一次启动

将前后端克隆到同一父目录中。以下命令在 PowerShell 中运行，已有源码可跳过克隆。

~~~powershell
git clone https://github.com/Kira4444/qianxing-backend.git backend
git clone https://github.com/Kira4444/qianxing-frontend.git frontend
cd backend
./init-dev.ps1
~~~

[初始化脚本](init-dev.ps1)会生成本机专用的 `.env`，已有文件时会停止。没有 PowerShell 时，复制 [.env.example](.env.example) 为 `.env`，每项填入独立随机生成的 64 位十六进制字符串。后面的命令都在后端仓库根目录执行。

### 方式 A · 用 Docker 启动全部后端服务

~~~sh
docker compose --profile api up -d --build
docker compose --profile api ps
docker compose --profile api logs -f api
~~~

首次构建需要下载基础镜像和 Maven 依赖。MySQL 和 Redis 健康检查通过后，Java 才开始启动。看到 Started RuoYiApplication 后用 Ctrl+C 退出日志查看，容器会继续运行。修改 Java 后重新执行第一条命令。

### 方式 B · 在 IDEA 中调试

仅启动数据库和缓存。如果刚用过方式 A，先在 Docker Desktop 的 qianxing-dev 项目中停止 api 容器。

~~~sh
docker compose up -d --wait
~~~

在 IDEA 打开根目录的 [pom.xml](pom.xml)，等待 Maven 导入完成，然后创建 Application 运行配置。

| 配置项 | 值 |
| --- | --- |
| JDK | 17 |
| Module | ruoyi-admin |
| Main class | `com.ruoyi.RuoYiApplication` |
| Working directory | 后端仓库根目录，包含 .env 和 dev.yml |
| Program arguments | `--spring.config.additional-location=file:./dev.yml` |

也可以直接打包并运行。下面第一条命令会执行测试。

~~~sh
mvn -pl ruoyi-admin -am package
java -jar ruoyi-admin/target/ruoyi-admin.jar --spring.config.additional-location=file:./dev.yml
~~~

切回方式 A 前，先停止 IDEA 或命令行启动的 Java 进程。

## 验证服务

| 项目 | 本机地址 | 预期结果 |
| --- | --- | --- |
| 测评目录 | [GET /qx/catalog](http://127.0.0.1:18080/qx/catalog) | 返回 JSON，包含 site.items |
| 管理端验证码 | [GET /captchaImage](http://127.0.0.1:18080/captchaImage) | 业务码 200 |
| MySQL | `127.0.0.1:13326` | 数据库和用户名均为 qianxing |
| Redis | `127.0.0.1:16399` | 密码见 .env 中 SPRING_DATA_REDIS_PASSWORD |

再按[前端指南](https://github.com/Kira4444/qianxing-frontend#readme)启动用户端和管理端，分别访问 [测评网站](http://127.0.0.1:5211) 和 [运营后台](http://127.0.0.1:5210/login)。

## 数据和配置

- 首次创建 MySQL 数据卷时，按序执行 `ry_20261117.sql`、`quartz.sql`、`qx.sql`、`qx-menu.sql`、`qx-voucher.sql`。已有卷不会自动重新导入，升级前请核对已有表和菜单，先备份再迁移。
- Compose 项目名为 `qianxing-dev`。MySQL、Redis 和容器上传文件分别放在 mysql-data、redis-data、uploads 卷中。本机 Java 的上传目录为用户主目录下的 .qianxing-dev/uploads，切换方式时上传文件不会自动同步。
- [dev.yml](dev.yml) 供本机 Java 使用，容器通过服务名 mysql、redis 访问依赖。数据库和缓存只映射至本机回环地址。
- 请保存原始 .env，避免已有数据库密码失配。未单独配置 qx.link-key 时，历史短链恢复依赖 token.secret。不要把 .env、真实订单或领取凭证提交到 Git。
- 开发库含若依示例账户，请修改默认密码。此配置仅供开发，不要直接向公网开放。

## 常见问题

| 现象 | 排查方法 |
| --- | --- |
| 18080 被占用 | 检查 IDEA 和 api 容器是否都在运行。 |
| IDEA 报配置缺失 | 确认工作目录、Program arguments 和 .env 四项均已填写。 |
| MySQL 无法登录 | 对照创建数据卷时使用的密码，修改环境变量不会重置已有账号密码。 |
| API 还没响应 | 查看 `docker compose --profile api ps` 和 `docker compose --profile api logs --tail 80 api`。 |
| 结束本次开发 | 在 Docker Desktop 停止 qianxing-dev 项目，保留数据卷。本机 Java 需在运行它的终端或 IDEA 中单独停止。 |

## 代码入口

- [测评、报告与核销接口](ruoyi-admin/src/main/java/com/ruoyi/web/controller/QxController.java)
- [领取链接](ruoyi-admin/src/main/java/com/ruoyi/web/controller/ClaimLinks.java)
- [十六型人格](ruoyi-admin/src/main/java/com/ruoyi/web/controller/Personality.java) · [灵魂原型](ruoyi-admin/src/main/java/com/ruoyi/web/controller/Soul.java)
- [上游若依说明](README-RuoYi.md) · [许可证](LICENSE)
