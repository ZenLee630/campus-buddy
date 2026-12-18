# FocusPet · 专注小宠

四主题可交互 UI 原型，使用原生 HTML、CSS 和 JavaScript 实现。

## 运行

直接打开 `index.html`，或在本目录运行：

```bash
python -m http.server 8080 --bind 127.0.0.1
```

访问 http://127.0.0.1:8080/ 。

## 文件

- `index.html` — 页面结构与演示入口
- `styles.css` — 四套主题、响应式布局和动效
- `app.js` — 计时、成长、统计、设置与本地数据逻辑
- `assets/` — 栗子立绘及像素素材

## 功能

支持安静计时器、磁带未来、苔藓与栗子、液态玻璃四套主题。包含首次说明、专注计时、完成与休息选择、统计、设置和备份导入导出。数据保存在浏览器本地。

## 演示参数

- `?preview&seed&page=stats&theme=cassette` — 载入示例统计
- `?preview&state=done&theme=moss` — 查看完成卡片
- `?preview` 使用临时数据，不读写本地存储

本项目为浏览器 UI 原型。系统通知、震动等原生能力需要在 Android 端接入。
