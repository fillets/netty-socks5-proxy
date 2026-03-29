# Netty SOCKS5 Proxy

基于 **Netty 4.1** 的轻量 **SOCKS5** 代理：客户端通过本服务与远端建立 **TCP** 隧道（浏览器、SSH、许多应用走 SOCKS5 的 TCP 场景）。

**语言 / Language:** 下文先 **中文**，后半为 **English**（内容对应，便于检索）。

---

## 中文

### 功能与协议支持

| 能力 | 说明 |
|------|------|
| **SOCKS5 CONNECT** | 支持目标为 **IPv4 / IPv6 / 域名** 的 TCP 连接，双向转发字节流。 |
| **无认证 / 用户名密码** | 未配置 `--user` 时使用 **NO_AUTH**；同时配置用户与密码时启用 **RFC 1929** 子协商。 |
| **UDP** | **不支持。** 未实现 SOCKS5 **UDP ASSOCIATE**；DNS/游戏等纯 UDP 走 SOCKS5 时无法使用本代理。 |
| **BIND** | **不支持。** 客户端若发 **BIND** 命令，会收到 **COMMAND_UNSUPPORTED** 并断开。 |

适用于：HTTP(S) 代理链、依赖 SOCKS5 TCP 的客户端等。**不适用于**需要 SOCKS5 UDP 的场景。

### 命令行参数说明

除 `-h` / `--help` 外，其余选项均需后跟一个值。优先级：**命令行 > 环境变量 > 默认值**。

| 选项 | 环境变量 | 默认值 | 作用 |
|------|----------|--------|------|
| `-b`, `--bind` | `SOCKS5_BIND` | `0.0.0.0` | 监听地址（可为 `127.0.0.1`、`::` 等合法主机名或 IP）。 |
| `-p`, `--port` | `SOCKS5_PORT` | `1080` | 监听端口（1–65535）。 |
| `--connect-timeout-ms` | `SOCKS5_CONNECT_TIMEOUT_MS` | `10000` | 代理向**目标主机**发起 TCP 连接的超时（毫秒）；过大易挂死，过小易误杀慢网。 |
| `--idle-read-seconds` | `SOCKS5_IDLE_READ_SECONDS` | `0`（关闭） | 若 **N 秒内客户端连接没有任何入站读事件**则关闭连接；`0` 表示不启用（适合长连接）。 |
| `--user` | `SOCKS5_USER` | （无） | 与 `--password` **成对**出现则开启 SOCKS5 用户名密码认证。 |
| `--password` | `SOCKS5_PASSWORD` | （无） | 同上；只配其一会报错。 |
| `-h`, `--help` | — | — | 打印帮助并退出（进程返回码 0）。 |

示例：

```bat
java -jar target\netty-socks5-proxy.jar --help
java -jar target\netty-socks5-proxy.jar -b 127.0.0.1 -p 1080
java -jar target\netty-socks5-proxy.jar -p 1080 --connect-timeout-ms 15000 --idle-read-seconds 300
java -jar target\netty-socks5-proxy.jar --user myuser --password mypass
```

### 构建与打包脚本说明

| 文件 | 作用 |
|------|------|
| `scripts/build.bat` / `scripts/build.sh` | 执行 `mvn -DskipTests package`，生成 **`target/netty-socks5-proxy.jar`**（shade 胖包）。 |
| `scripts/package-exe.bat` | 用 **`jpackage --type app-image`** 生成 **`dist/NettySocks5Proxy/`**（内含 `NettySocks5Proxy.exe` 与内置运行时）；**需 `JAVA_HOME`**。 |
| `scripts/package-inno-installer.bat` | 先执行上一步，再用 **Inno Setup（ISCC）** 把整目录打成 **单个安装包**：**`dist/inno-installer/NettySocks5Proxy-Setup-1.0.0.exe`**；**需 `JAVA_HOME` + Inno（可用 `INNO_SETUP` 指目录）**。 |
| `scripts/package-exe-installer.bat` | 使用 **`jpackage --type exe`**（**WiX**：`candle`/`light`），产物在 **`dist/installer/`**；与 Inno **无关**。可用环境变量 **`WIX`** 指向 WiX 的 `bin`。 |

打包常用环境变量（按需设置）：

| 变量 | 用途 |
|------|------|
| `JAVA_HOME` | 指向 **完整 JDK**（含 `jpackage`），打原生目录 / 安装包时必填。 |
| `MVN_CMD` | 指向 `mvn.cmd` 全路径；本机未把 Maven 加入 **PATH** 时使用。 |
| `INNO_SETUP` | Inno 安装目录（含 `ISCC.exe`），例如 `C:\Program Files (x86)\Inno Setup 6`。 |
| `WIX` | WiX 的 `bin` 目录（含 `candle.exe` / `light.exe`），用于 `package-exe-installer.bat`。 |

### 环境要求

- **JDK 21**（开发、测试、`jpackage`）
- **Apache Maven 3.9+**（构建）
- Windows 打 exe / 安装包：见上表脚本说明

### 构建与测试

```bat
scripts\build.bat
```

无 `mvn` 时：

```bat
set "MVN_CMD=C:\Program Files\JetBrains\IntelliJ IDEA 2025.3.4\plugins\maven\lib\maven3\bin\mvn.cmd"
scripts\build.bat
```

```bash
chmod +x scripts/build.sh && ./scripts/build.sh
```

```bash
mvn test
```

产物：**`target/netty-socks5-proxy.jar`**（建议 `mvn clean package` 避免旧 artifact 残留）。

### Windows 打包形态说明

Java 需要 **JVM**。`jpackage` 要么把运行时放在应用目录旁（**app-image**），要么做成安装包（**exe/msi**，常需 **WiX**）。不存在「官方支持的一个极小 exe 内藏完整 HotSpot 且永不落盘」的方案；若要真正单文件原生程序，需 **GraalVM Native Image** 等（本仓库未集成）。

- **A）绿色目录：** `scripts/package-exe.bat` → 分发 **`dist/NettySocks5Proxy/`** 整夹。  
- **B）单文件安装包 + 已装 Inno：** `scripts/package-inno-installer.bat` → **`dist/inno-installer/*.exe`**。  
- **C）jpackage 官方 exe 安装包 + WiX：** `scripts/package-exe-installer.bat` → **`dist/installer/`**。  

### 源码与配置路径

| 路径 | 说明 |
|------|------|
| `src/main/java/com/nettyproxy/socks5/` | SOCKS5 服务、中继、配置解析 |
| `src/test/java/com/nettyproxy/socks5/` | 单元测试 |
| `packaging/NettySocks5Proxy.iss` | Inno 安装脚本（`package-inno-installer.bat` 使用） |

---

## English

### Features & protocol support

| Capability | Notes |
|------------|--------|
| **SOCKS5 CONNECT** | TCP tunnel to **IPv4, IPv6, or domain**; byte-stream relay in both directions. |
| **Auth** | **NO_AUTH** by default; **RFC 1929** username/password when both `--user` and `--password` are set. |
| **UDP** | **Not supported.** **UDP ASSOCIATE** is not implemented (no SOCKS5 UDP relay). |
| **BIND** | **Not supported.** Clients receive **COMMAND_UNSUPPORTED** and the connection is closed. |

Use this proxy for TCP-over-SOCKS5 workloads. **Do not expect** SOCKS5 UDP (e.g. some DNS or gaming stacks) to work.

### Command-line options

Every option except `-h` / `--help` takes a value. Precedence: **CLI > environment variable > default**.

| Option | Environment variable | Default | Purpose |
|--------|----------------------|---------|---------|
| `-b`, `--bind` | `SOCKS5_BIND` | `0.0.0.0` | Listen address (hostname or IP, e.g. `127.0.0.1`, `::`). |
| `-p`, `--port` | `SOCKS5_PORT` | `1080` | Listen port (1–65535). |
| `--connect-timeout-ms` | `SOCKS5_CONNECT_TIMEOUT_MS` | `10000` | Timeout (ms) when the proxy **connects outbound** to the target host. |
| `--idle-read-seconds` | `SOCKS5_IDLE_READ_SECONDS` | `0` (off) | Close the client connection if there is **no inbound read** for **N** seconds; `0` disables (good for long-lived tunnels). |
| `--user` | `SOCKS5_USER` | (none) | Enable password auth together with `--password`. |
| `--password` | `SOCKS5_PASSWORD` | (none) | Same; setting only one is an error. |
| `-h`, `--help` | — | — | Print help and exit successfully. |

Examples:

```bat
java -jar target\netty-socks5-proxy.jar --help
java -jar target\netty-socks5-proxy.jar -b 127.0.0.1 -p 1080
java -jar target\netty-socks5-proxy.jar -p 1080 --connect-timeout-ms 15000 --idle-read-seconds 300
java -jar target\netty-socks5-proxy.jar --user myuser --password mypass
```

### Build & packaging scripts

| File | What it does |
|------|----------------|
| `scripts/build.bat`, `scripts/build.sh` | Runs `mvn -DskipTests package` → **`target/netty-socks5-proxy.jar`** (shaded fat JAR). |
| `scripts/package-exe.bat` | **`jpackage --type app-image`** → **`dist/NettySocks5Proxy/`** (launcher `.exe` + bundled runtime). Needs **`JAVA_HOME`**. |
| `scripts/package-inno-installer.bat` | Runs the above, then **Inno Setup (ISCC)** to build **one** setup executable under **`dist/inno-installer/`**. Needs **`JAVA_HOME`** + Inno (optional **`INNO_SETUP`**). |
| `scripts/package-exe-installer.bat` | **`jpackage --type exe`** using **WiX** (`candle` / `light`). Output under **`dist/installer/`**. Optional **`WIX`** = WiX `bin` directory. |

Common environment variables for packaging:

| Variable | Purpose |
|----------|---------|
| `JAVA_HOME` | Full **JDK** (includes `jpackage`). |
| `MVN_CMD` | Full path to `mvn.cmd` if `mvn` is not on `PATH`. |
| `INNO_SETUP` | Folder containing **Inno’s `ISCC.exe`**. |
| `WIX` | WiX **bin** folder for `package-exe-installer.bat`. |

### Requirements

- **JDK 21** (dev, tests, `jpackage`)
- **Apache Maven 3.9+**

### Build & test

```bat
scripts\build.bat
```

If `mvn` is missing from `PATH`:

```bat
set "MVN_CMD=C:\Program Files\JetBrains\IntelliJ IDEA 2025.3.4\plugins\maven\lib\maven3\bin\mvn.cmd"
scripts\build.bat
```

```bash
chmod +x scripts/build.sh && ./scripts/build.sh
```

```bash
mvn test
```

Artifact: **`target/netty-socks5-proxy.jar`** (`mvn clean package` avoids stale jars from old coordinates).

### Windows packaging models

See the **中文** section above for the same **A / B / C** flow (app-image, Inno installer, WiX `jpackage` installer) and the note on **Native Image**.

### Project layout

| Path | Description |
|------|-------------|
| `src/main/java/com/nettyproxy/socks5/` | SOCKS5 server, relay, CLI config |
| `src/test/java/com/nettyproxy/socks5/` | Unit tests |
| `packaging/NettySocks5Proxy.iss` | Inno script for `package-inno-installer.bat` |
