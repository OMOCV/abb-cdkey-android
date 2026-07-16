# ABB CDKey — RAPID 程序加密工具 (Android)

ABB RobotWare RAPID 程序加密/解密工具，从 `cdkey_CHS.exe` 移植到 Android。

## 功能

- 🔒 **加密** RAPID 程序文件（防篡改）
- 🔓 **解密** 已加密文件（查看/编辑）
- 支持任意文件格式（.mod / .sys / .prg 等）

## 编译

### 使用 GitHub Actions（推荐，无需本地环境）

1. Fork 本仓库到你的 GitHub
2. 进入 Actions 标签页 → 选择 `Build Release APK`
3. 点击 **Run workflow**
4. 构建完成后在 Artifacts 下载 APK

### 本地编译

需要：JDK 17、Android SDK (API 34)

```bash
./gradlew assembleRelease
# APK 在 app/build/outputs/apk/release/
```

## 算法说明

完整还原自原始 Windows 程序的加密算法：
- 密钥种子基于文件名派生
- 流密码逐字节加密
- 文件头含魔数 `0xFD` 标识加密状态
