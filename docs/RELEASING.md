# 发布流程

## 自动出包（GitHub Actions）

`.github/workflows/release.yml`：打 tag 即自动「跑单测 → 用正式密钥打包 → 核验证书 → 建 Release 并挂 APK」。

### 发一版只要两步

1. 改 `app/build.gradle.kts` 的 `versionCode`（递增）与 `versionName`
2. 打 tag 并推上去：

```bash
git tag v2.4.0 && git push origin v2.4.0
```

CI 会产出 `LoveqPodcast-v2.4.0.apk` 挂到同名 Release 上。也可以在 Actions 页面手动触发（`workflow_dispatch`），填要发布的 tag。

### 仓库 Secrets

在 Settings → Secrets and variables → Actions 配置：

| Secret | 内容 |
|---|---|
| `KEYSTORE_BASE64` | `base64 -i loveq-release.jks \| tr -d '\n'` 的结果 |
| `KEYSTORE_PASSWORD` | 签名库密码 |
| `KEY_ALIAS` | `loveq` |
| `KEY_PASSWORD` | 该别名对应的密码 |

当前签名证书 SHA-256：`E5:11:0D:61:79:64:A5:83:80:AB:81:CF:AB:F8:C3:AC:13:41:76:01:81:F9:EF:3D:DF:C2:3A:4D:87:9C:08:DD`
（应用内升级的「闸②」比对的就是这个证书，换钥匙等于所有老用户必须卸载重装）

### workflow 里刻意加的三道护栏

1. **密钥缺失直接失败**：`build.gradle.kts` 拿不到 `keystore.properties` 时会静默退回 debug 签名，那种包会让老用户的应用内升级永远失败
2. **tag 必须等于 `v<versionName>`**：App 从 tag 解析版本名比对
3. **action 全部 pin 到 commit SHA**：第三方 action 能直接读取 secret，浮动 tag 被劫持就全泄了

### 安全边界

Secrets 对公开仓库的访客不可见，fork 提的 PR 也拿不到。但**任何有 write 权限的人**都能推一个 workflow 把密钥打印出来。
因此：账号开 2FA，不给协作者 write 权限。keystore 泄露意味着别人能签出证书与已装应用相同的恶意包，且**不可逆**。

## 手动出包（兜底）

CI 不可用时仍可在本机出包：

```bash
./gradlew :app:testDebugUnitTest --offline --console=plain
./gradlew :app:assembleRelease --offline --console=plain
# 产物：app/build/outputs/apk/release/app-release.apk
```

签名来自项目根目录的 `keystore.properties`（不入库，模板见 `keystore.properties.example`）。
打出的包改名为 `LoveqPodcast-v<versionName>.apk` 后挂 Release。
