$secret = "ksynerx-vietful-secret-2026"

function Get-VietfulHmac($rawBody, $secretKey) {
    $hmac = New-Object System.Security.Cryptography.HMACSHA256
    $hmac.Key = [System.Text.Encoding]::UTF8.GetBytes($secretKey)
    $hash = $hmac.ComputeHash([System.Text.Encoding]::UTF8.GetBytes($rawBody))
    return [Convert]::ToBase64String($hash)
}

Write-Host "=== 1. Initial CDMS stats ==="
Invoke-RestMethod "http://localhost:8080/api/v1/cdms/stats" | ConvertTo-Json -Depth 3

Write-Host "`n=== 2. Test Webhook Exactly-Once (Fresh -> Duplicate -> Stale) ==="
$eventId = [guid]::NewGuid().ToString()
$nowEpoch = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$staleEpoch = $nowEpoch - 3600

$freshBody = "{`"event`":`"INV_CHANGED`",`"id`":`"$eventId`",`"timestamp`":$nowEpoch,`"warehouseCode`":`"TTNC`",`"changedReason`":`"ADJUSTMENT_COMPLETED`",`"items`":[{`"unitCode`":`"CAI`",`"sku`":`"SKU-CDMS-001`",`"partnerSKU`":`"CDMS-TEST-001`",`"conditionTypeCode`":`"NEW`",`"changeQty`":88}]}"
$freshSig = Get-VietfulHmac $freshBody $secret
Invoke-RestMethod -Method Post -ContentType "application/json" -Headers @{ "x-vf-hmacsha256" = $freshSig } -Body $freshBody "http://localhost:8080/api/v1/cdms/webhooks/vietful" | ConvertTo-Json -Depth 4

Invoke-RestMethod -Method Post -ContentType "application/json" -Headers @{ "x-vf-hmacsha256" = $freshSig } -Body $freshBody "http://localhost:8080/api/v1/cdms/webhooks/vietful" | ConvertTo-Json -Depth 4

$staleEventId = [guid]::NewGuid().ToString()
$staleBody = "{`"event`":`"INV_CHANGED`",`"id`":`"$staleEventId`",`"timestamp`":$staleEpoch,`"warehouseCode`":`"TTNC`",`"changedReason`":`"ADJUSTMENT_COMPLETED`",`"items`":[{`"unitCode`":`"CAI`",`"sku`":`"SKU-CDMS-001`",`"partnerSKU`":`"CDMS-TEST-001`",`"conditionTypeCode`":`"NEW`",`"changeQty`":50}]}"
$staleSig = Get-VietfulHmac $staleBody $secret
Invoke-RestMethod -Method Post -ContentType "application/json" -Headers @{ "x-vf-hmacsha256" = $staleSig } -Body $staleBody "http://localhost:8080/api/v1/cdms/webhooks/vietful" | ConvertTo-Json -Depth 4

Write-Host "`n=== 3. Change history for CDMS-TEST-001 ==="
Invoke-RestMethod "http://localhost:8080/api/v1/cdms/products/CDMS-TEST-001/changes" | ConvertTo-Json -Depth 4

Write-Host "`n=== 4. Trigger manual poll ==="
Invoke-RestMethod -Method Post "http://localhost:8080/api/v1/cdms/poll/trigger" | ConvertTo-Json -Depth 3

Write-Host "`n=== 5. Final CDMS stats ==="
Invoke-RestMethod "http://localhost:8080/api/v1/cdms/stats" | ConvertTo-Json -Depth 3
