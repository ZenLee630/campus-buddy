# 把本机 qq-bridge 配置里的 DeepSeek API key 复制到剪贴板（不打印、不落盘）。
# 用途：重装 App / 清数据 / 换真机时，设置 → AI 聊天 → API 密钥 直接粘贴。
# 来源：C:\Users\sora\Documents\deepseek-harness\qq-bridge\config.json → webSearch.apiKey（本机已有配置）
$cfg = "C:\Users\sora\Documents\deepseek-harness\qq-bridge\config.json"
if (-not (Test-Path $cfg)) { Write-Host "找不到 qq-bridge config.json"; exit 1 }
$k = (Get-Content $cfg -Raw -Encoding UTF8 | ConvertFrom-Json).webSearch.apiKey
if (-not $k) { Write-Host "config 里没有 webSearch.apiKey"; exit 1 }
Set-Clipboard -Value $k
Write-Host "已复制到剪贴板（$($k.Length) 位，未显示）。去 App：设置 → AI 聊天 → API 密钥 粘贴 → 保存密钥 → 测试连接。"
