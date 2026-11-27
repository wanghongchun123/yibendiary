# 一本日记

仿《一本日记》(com.chenupt.day) 的安卓日记 App 精简版。Kotlin 原生开发，纯本地运行，数据存在本机 SQLite，无云同步、无登录。

## 一、核心功能

### 1. 日历与日记
- 月历左右跟手滑动翻页，写过日记的日期显示深青实心圆
- 今天 / 选中日期用「外白圈 + 内红圈」标记
- 点日期查看当天日记，主页显示整月日记列表

### 2. 编辑
- 底部羽毛笔按钮新建日记
- 底部对号保存后变灰，再次编辑恢复彩色
- 左右滑动切换上 / 下篇，切换前自动保存当前内容
- 逐字删除 / 反删除、撤销 / 重做、字号调节

### 3. 详情
- 左右滑动切换上 / 下篇
- 正文下方显示字数
- 顶栏复制 / 删除

### 4. 隐藏日记
- 密码保护，隐藏模式下滑动只在隐藏日记间切换

### 5. 导入导出
- JSON 格式，可完整回导（含隐藏日记）
- 支持「按月导入 / 按月导出 / 全部导入 / 全部导出」
- 按月导出列出实际有日记的月份供选择

### 6. 个性化与关于
- 全局字体大小、自定义背景色
- 主页显示连续记录天数
- 关于页：版本 + 作者（鸿）+ 改动说明

## 二、技术栈
- 原生 Android + Kotlin，无第三方库（仅 androidx + material + viewpager2）
- 本地 SQLite，无网络依赖
- AGP 9.4.1 + Gradle 9.6.0，JDK 17，compileSdk 34 / minSdk 21 / targetSdk 34

## 三、构建

```bash
cd diary-app
/f/WorkBuddy/工具箱/tools/gradle-9.6.0/bin/gradle assembleRelease --no-daemon
```

- 编译产物自动命名为中文名并带版本号，如 `一本日记_v1.0.2.apk`
- 签名：zipalign + apksigner（keystore `materialfiles`）
- 工程路径含中文，`gradle.properties` 已配置 `android.overridePathCheck=true`

## 四、版本
当前版本：**v1.0.2**，详见 `版本记录.md`。

历史版本 APK 见 `成品apk/` 目录。
