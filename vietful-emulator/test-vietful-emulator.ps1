Write-Host "=== 1. Get product list (Page 0, Size 5) ==="
Invoke-RestMethod "http://localhost:8081/api/v1/Products?PageIndex=0&PageSize=5" | ConvertTo-Json -Depth 4

Write-Host "`n=== 2. Create product ==="
$createBody = '[{"unitCode":"CAI","sku":"SKU-TEST-001","partnerSKU":"VF-TEST-001","productName":"Test Emulator Keyboard"}]'
$created = Invoke-RestMethod -Method Post -ContentType "application/json" -Body $createBody "http://localhost:8081/api/v1/Products"
$created | ConvertTo-Json -Depth 4
$productId = $created[0].productId

Write-Host "`n=== 3. Update product id=$productId ==="
$updateBody = '{"unitCode":"HOP","productName":"Test Emulator Keyboard V2"}'
Invoke-RestMethod -Method Put -ContentType "application/json" -Body $updateBody "http://localhost:8081/api/v1/Products/$productId" | ConvertTo-Json -Depth 4

Write-Host "`n=== 4. Get product inventory ==="
Invoke-RestMethod "http://localhost:8081/api/v1/Products/inventories?PageIndex=0&PageSize=5" | ConvertTo-Json -Depth 4

Write-Host "`n=== 5. Trigger 2 random mutations (without webhook) ==="
Invoke-RestMethod -Method Post "http://localhost:8081/emulator/admin/mutate?count=2&pushWebhook=false" | ConvertTo-Json -Depth 4

Write-Host "`n=== 6. Test fault injection (enable 503 then recover) ==="
Invoke-RestMethod -Method Post -ContentType "application/json" -Body '{"unavailable":true,"errorRatePercent":0,"artificialLatencyMs":0}' "http://localhost:8081/emulator/admin/fault" | ConvertTo-Json -Depth 3
Invoke-RestMethod -Method Post -ContentType "application/json" -Body '{"unavailable":false,"errorRatePercent":0,"artificialLatencyMs":0}' "http://localhost:8081/emulator/admin/fault" | ConvertTo-Json -Depth 3
