# Add project specific ProGuard rules here.

# ---- 车机仪表盘写入工具（BydClusterSongTool）----
# 这个类**不是**在应用进程里跑的，而是被 adb shell 用
#   CLASSPATH=<base.apk> app_process /system/bin cn.loveq.podcast.cluster.BydClusterSongTool 11 1 <b64>
# 按**全限定类名反射加载**。R8 一旦改名或删掉它，车机上就是 ClassNotFoundException，
# 而这条路径没有编译期引用能兜住 —— 必须整类保留（含 main 方法）。
-keep class cn.loveq.podcast.cluster.BydClusterSongTool { *; }
-keep class cn.loveq.podcast.cluster.ClusterCard { *; }
-keep class cn.loveq.podcast.cluster.ClusterCardCommand { *; }
-keep class cn.loveq.podcast.cluster.ClusterCardResult { *; }
-keep class cn.loveq.podcast.cluster.Base64Codec { *; }

# ---- 官网 HTML 解析（Jsoup）----
# Jsoup 是普通 jar，不随包提供 consumer 规则；虽然本项目是直接调用（没有反射），
# 但它内部结构复杂、又无法在模拟器上跑一遍冒烟，保留其全部类最省心。
# 代价只有几百 KB，换来「解析永远不会因为更名/裁剪而悄悄坏掉」。
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# 缺失的可选注解（jsr305）在 R8 里只是警告，不必让它刷屏
-dontwarn javax.annotation.**
