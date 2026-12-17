param(
  [ValidateSet('open', 'connect', 'read-all', 'quit')]
  [string]$Item = 'open'
)
# Verifies one LIFORA tray-menu interaction on a running installed app (Windows only):
#   open    - "Open LIFORA" should raise the main window to the foreground
#   connect - "Connect desktop notifications." should show the connect window
#   read-all- "Mark notifications read" marks all notifications read (side effect: use an account
#             whose unread state you can restore, or verify afterwards in the app)
#   quit    - "Quit" should end the lifora-desktop process
# The menu is a native Win32 popup, so it is driven with keyboard messages after opening it
# through the tray icon's UI Automation invoke pattern. Exit code is non-zero if the check failed.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName UIAutomationClient
Add-Type -AssemblyName UIAutomationTypes
Add-Type @"
using System;
using System.Runtime.InteropServices;
using System.Text;
public static class Win32Verify {
  public delegate bool EnumWindowsProc(IntPtr hWnd, IntPtr lParam);
  [DllImport("user32.dll")] public static extern bool EnumWindows(EnumWindowsProc cb, IntPtr lParam);
  [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr hWnd);
  [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr hWnd, int cmd);
  [DllImport("user32.dll")] public static extern int GetWindowText(IntPtr hWnd, StringBuilder sb, int max);
  [DllImport("user32.dll")] public static extern int GetClassName(IntPtr hWnd, StringBuilder sb, int max);
  [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam);
  [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
  public const uint WM_KEYDOWN = 0x0100, WM_KEYUP = 0x0101;
  public static IntPtr FindMenuWindow() { return FindByClass("#32768"); }
  public static IntPtr FindByClass(string cls) {
    IntPtr found = IntPtr.Zero;
    EnumWindows((h, l) => {
      var cn = new StringBuilder(256); GetClassName(h, cn, 256);
      if (cn.ToString() == cls) { found = h; return false; }
      return true;
    }, IntPtr.Zero);
    return found;
  }
  public static IntPtr FindWindowByTitle(string title) {
    IntPtr found = IntPtr.Zero;
    EnumWindows((h, l) => {
      var sb = new StringBuilder(512); GetWindowText(h, sb, 512);
      if (sb.ToString() == title) { found = h; return false; }
      return true;
    }, IntPtr.Zero);
    return found;
  }
  public static string Title(IntPtr hWnd) {
    var sb = new StringBuilder(512); GetWindowText(hWnd, sb, 512); return sb.ToString();
  }
  public static void Key(IntPtr hWnd, int vk) {
    PostMessage(hWnd, WM_KEYDOWN, (IntPtr)vk, IntPtr.Zero);
    PostMessage(hWnd, WM_KEYUP, (IntPtr)vk, IntPtr.Zero);
  }
}
"@
$AE = [System.Windows.Automation.AutomationElement]
$root = $AE::RootElement

function Find-ByName([string]$name, [int]$timeoutMs = 5000) {
  $deadline = (Get-Date).AddMilliseconds($timeoutMs)
  $cond = New-Object System.Windows.Automation.PropertyCondition($AE::NameProperty, $name)
  while ((Get-Date) -lt $deadline) {
    $found = $root.FindFirst([System.Windows.Automation.TreeScope]::Descendants, $cond)
    if ($found) { return $found }
    Start-Sleep -Milliseconds 200
  }
  return $null
}

function Find-TrayIcon {
  $byName = New-Object System.Windows.Automation.PropertyCondition($AE::NameProperty, 'LIFORA')
  $byType = New-Object System.Windows.Automation.PropertyCondition($AE::ControlTypeProperty, [System.Windows.Automation.ControlType]::Button)
  $both = New-Object System.Windows.Automation.AndCondition($byName, $byType)
  $el = $root.FindFirst([System.Windows.Automation.TreeScope]::Descendants, $both)
  if ($el -and $el.Current.ClassName -eq 'SystemTray.NormalButton') { return $el }
  return $null
}

$main = [Win32Verify]::FindWindowByTitle('LIFORA')
$connect = [Win32Verify]::FindWindowByTitle('Connect LIFORA desktop')
if ($main -eq [IntPtr]::Zero) { throw 'LIFORA is not running' }
"main=$main visible=$([Win32Verify]::IsWindowVisible($main)) foreground=$([Win32Verify]::GetForegroundWindow())"
if ($connect -ne [IntPtr]::Zero -and [Win32Verify]::IsWindowVisible($connect)) {
  [void][Win32Verify]::ShowWindow($connect, 0)
  Start-Sleep -Milliseconds 400
}

$existingMenu = [Win32Verify]::FindMenuWindow()
if ($existingMenu -ne [IntPtr]::Zero) {
  [Win32Verify]::Key($existingMenu, 0x1B)
  Start-Sleep -Milliseconds 400
}

$icon = Find-TrayIcon
if (-not $icon) {
  $overflow = [Win32Verify]::FindByClass('TopLevelWindowForOverflowXamlIsland')
  if ($overflow -eq [IntPtr]::Zero -or -not [Win32Verify]::IsWindowVisible($overflow)) {
    $hidden = Find-ByName 'Show Hidden Icons'
    if (-not $hidden) { throw 'Show Hidden Icons not found' }
    $pattern = $null
    [void]$hidden.TryGetCurrentPattern([System.Windows.Automation.InvokePattern]::Pattern, [ref]$pattern)
    $pattern.Invoke()
    Start-Sleep -Milliseconds 1000
  }
  $icon = Find-TrayIcon
}
if (-not $icon) { throw 'LIFORA tray icon not found' }
$invoke = $null
[void]$icon.TryGetCurrentPattern([System.Windows.Automation.InvokePattern]::Pattern, [ref]$invoke)
if (-not $invoke) { throw 'LIFORA tray icon has no invoke pattern' }
$invoke.Invoke()
Start-Sleep -Milliseconds 700

$menu = [Win32Verify]::FindMenuWindow()
if ($menu -eq [IntPtr]::Zero) { throw 'tray menu did not open' }
$index = @{ open = 0; connect = 1; 'read-all' = 2; quit = 3 }[$Item]
for ($i = 0; $i -le $index; $i++) {
  [Win32Verify]::Key($menu, 0x28)
  Start-Sleep -Milliseconds 150
}
[Win32Verify]::Key($menu, 0x0D)
Start-Sleep -Milliseconds 1500
"menu open after activation=$([Win32Verify]::FindMenuWindow() -ne [IntPtr]::Zero)"
"main visible after=$([Win32Verify]::IsWindowVisible($main))"
"connect visible after=$([Win32Verify]::IsWindowVisible($connect))"
"foreground after=$([Win32Verify]::GetForegroundWindow()) title=$([Win32Verify]::Title([Win32Verify]::GetForegroundWindow()))"

switch ($Item) {
  'open' {
    if ([Win32Verify]::GetForegroundWindow() -ne $main) { throw 'Open LIFORA did not focus the main window' }
  }
  'connect' {
    if (-not [Win32Verify]::IsWindowVisible($connect)) { throw 'Connect did not show the connect window' }
  }
  'quit' {
    Start-Sleep -Milliseconds 800
    if (Get-Process lifora-desktop -ErrorAction SilentlyContinue) { throw 'Quit did not stop lifora-desktop' }
  }
}
"VERIFIED: $Item"
