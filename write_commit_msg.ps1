$msg = @"
fix: flushRecords预检session存在性，防止外键约束违规

数据库切换（PostgreSQL→H2降级）或重建后，旧session_id在新库中不存在，
批量INSERT触发REFERENTIAL INTEGRITY异常。新增filterExistingSessions()
用标准SQL预检，跳过孤儿记录，兼容PostgreSQL和H2。
"@
[System.IO.File]::WriteAllText("$PSScriptRoot\.git\COMMIT_MSG", $msg, [System.Text.Encoding]::UTF8)
