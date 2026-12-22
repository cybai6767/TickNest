# TickNest｜时巢

## 0.0.3

- 全屏计时的「屏幕常亮」开关增加操作反馈。首次导入学习背景音后自动启用，保留之前手动关闭的选择。
- 正计时、倒计时和番茄钟在前台结束学习时，按设置播放提示音并振动。进入休息时暂停学习背景音。前台主动结束与自动到点同时发生时只提醒一次。
- **设置 → 测试提醒** 可分别测试学习结束、休息开始、休息结束的前台提醒和系统通知。
- 各科学习时长新增实心饼图，扇区标出科目，外侧引线显示时长。多日统计增加日均用时。保留环形图、条形图和学习趋势的柱状图、折线图。
- 调试版改名为「时巢 Dev」，可与正式版同时安装，学习记录各自保存。
- 设置新增自动检查更新、手动检查和更新日志。正式版支持下载并校验 GitHub 安装包，经系统确认后覆盖安装。

## 0.0.2

- 打开 **统计 → 各科学习时长**，默认用环形图查看所选时间内各科的用时分布。圆心显示总时长，点扇区或对应的图例可以查看这一项的时长和占比，再点一次回到总计。
- **各科学习时长** 可切换环形图和条形图。上方的 **学习时长** 保留柱状图和折线图，方便对照每天的学习趋势。
- 超过 7 个有学习记录的科目时，环形图单独显示用时最多的 6 项，其余归入「其他」。图下仍列出每一项的时长和占比。
- 切换统计周期时，环形图会随数据更新。支持简体中文、English 和深浅色外观。

## 0.0.1

时巢首个公开安装版，支持 Android 8.0 及以上。

- 支持正计时、倒计时和番茄钟。开始前或计时中可以选择科目，保存草稿时自动带入，也可以在结束后再选。
- 按天或按周查看学习时长和科目占比，支持补录和本地备份。
- Android 16 及以上支持实时通知。番茄钟显示分段进度、当前轮次和下一阶段。超级岛的显示效果取决于手机系统和通知设置。
- Android 13 及以上首次开始或继续计时时申请通知权限。拒绝后仍可计时，稍后可从专注页或设置中开启通知。

- 新增简体中文和 English 切换，覆盖计时、统计、通知、备份和校验提示。
- 外观默认跟随系统，仍可手动选择深色或浅色。
- 启用时巢图标、独立应用 ID 和仓库地址。备份文件改用 ticknest 前缀，保留原有数据格式。

## 上游 Zaman 的版本历史

以下内容保留自原项目，版本号和发布记录归属 Zaman。

## 1.1.1

Version code 7.

- Preview photos and GIFs behind the full-screen clock. Fit the whole image or drag to adjust the crop before saving.
- Compact notification and sound settings, including a preview for looping study audio.
- Put Pomodoro reset choices in one control, default new Stats preferences to rolling periods, and group Backup & Data above the GitHub link at the bottom of Settings.

## 1.1.0

Version code 5.

- Use a GIF for the full-screen clock background or choose from more clock fonts.
- Loop a local audio file during study sessions.
- Choose cues for study completion, break start and break completion. Preview tones in Settings or send an Android test alert.
- Pause and resume the timer from the floating clock.
- See how many consecutive days you’ve reached your study goal.
- Find timer and notification controls higher in Settings.
- Use the new frameless watch logo.

## 1.0.0 · 6 December 2026

Version code 4. The first stable version brings the offline stopwatch, countdown and Pomodoro timers, session history, optional goals, full-screen clock and local backup and restore. It includes the third-party library and font notices in the APK.

Restoring a backup preserves the full text of saved session topics and notes.

The stable app ID is `io.github.yi435.zaman`. Testers can move their data with **Settings → Backup & Data**.

## 0.1.0-rc.1 · 1 December 2026

Private testing prerelease (version code 2).

- Stats can show calendar periods or the last 24 hours, 7 days and 30 days.
- The full-screen clock shows whether the screen will stay awake. Controls work in portrait and landscape.
- Alert settings identify the imported sound before removal.

This candidate also includes the offline stopwatch, Pomodoro and countdown timers, optional session saving, subject and daily goals, timer notifications, picture-in-picture and local backup/restore.
