# Kick Codeoxy TV — Emülatör Kumandası
# Emülatörün kendi D-pad paneli tuş göndermediği için bu pencere adb üzerinden
# gerçek tuş olayları yollar. Çalıştır, üstte kalır, butonlara tıkla.

$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"

Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing

function Send-Key([string]$key) {
    Start-Process -FilePath $adb -ArgumentList "shell", "input", "keyevent", $key -WindowStyle Hidden
}

$form = New-Object System.Windows.Forms.Form
$form.Text = "TV Kumanda"
$form.Size = New-Object System.Drawing.Size(230, 330)
$form.TopMost = $true
$form.FormBorderStyle = "FixedToolWindow"
$form.BackColor = [System.Drawing.Color]::FromArgb(11, 14, 15)
$form.KeyPreview = $true

function New-Btn([string]$label, [int]$x, [int]$y, [int]$w, [int]$h, [string]$key) {
    $b = New-Object System.Windows.Forms.Button
    $b.Text = $label
    $b.Location = New-Object System.Drawing.Point($x, $y)
    $b.Size = New-Object System.Drawing.Size($w, $h)
    $b.BackColor = [System.Drawing.Color]::FromArgb(30, 34, 37)
    $b.ForeColor = [System.Drawing.Color]::FromArgb(83, 252, 24)
    $b.FlatStyle = "Flat"
    $b.Font = New-Object System.Drawing.Font("Segoe UI", 12, [System.Drawing.FontStyle]::Bold)
    $b.Add_Click({ Send-Key $key }.GetNewClosure())
    # Butona tıklanınca odak butonda kalmasın ki klavye kısayolları da çalışsın
    $b.TabStop = $false
    $form.Controls.Add($b)
    return $b
}

# D-pad düzeni
New-Btn "▲"    85  15  50 45 "KEYCODE_DPAD_UP"     | Out-Null
New-Btn "◀"    25  65  50 45 "KEYCODE_DPAD_LEFT"   | Out-Null
New-Btn "OK"   85  65  50 45 "KEYCODE_DPAD_CENTER" | Out-Null
New-Btn "▶"   145  65  50 45 "KEYCODE_DPAD_RIGHT"  | Out-Null
New-Btn "▼"    85 115  50 45 "KEYCODE_DPAD_DOWN"   | Out-Null

# Alt sıra: geri / ana ekran
New-Btn "◁ Geri"  25 180  80 40 "KEYCODE_BACK" | Out-Null
New-Btn "⌂ Ana"  115 180  80 40 "KEYCODE_HOME" | Out-Null

$hint = New-Object System.Windows.Forms.Label
$hint.Text = "Klavye de calisir: ok tuslari,`nEnter=OK, Backspace=Geri"
$hint.ForeColor = [System.Drawing.Color]::FromArgb(155, 161, 166)
$hint.Location = New-Object System.Drawing.Point(25, 235)
$hint.Size = New-Object System.Drawing.Size(180, 40)
$form.Controls.Add($hint)

# Bu pencere odaktayken klavye tuşları da emülatöre gitsin
$form.Add_KeyDown({
    param($s, $e)
    switch ($e.KeyCode) {
        "Up"     { Send-Key "KEYCODE_DPAD_UP";     $e.Handled = $true }
        "Down"   { Send-Key "KEYCODE_DPAD_DOWN";   $e.Handled = $true }
        "Left"   { Send-Key "KEYCODE_DPAD_LEFT";   $e.Handled = $true }
        "Right"  { Send-Key "KEYCODE_DPAD_RIGHT";  $e.Handled = $true }
        "Enter"  { Send-Key "KEYCODE_DPAD_CENTER"; $e.Handled = $true }
        "Back"   { Send-Key "KEYCODE_BACK";        $e.Handled = $true }
        "Escape" { Send-Key "KEYCODE_BACK";        $e.Handled = $true }
    }
})

[void]$form.ShowDialog()
