# Zenith media helper for Windows: reports what's playing (Spotify, a browser playing YouTube, any app that shows in
# Windows' media pop-up) and takes play/pause/next/previous commands. Started by the mod and stopped with it.
#
# Out (one JSON object per line):  {"title","artist","album","app","playing","pos","dur","art","canPrev","canNext"}  or  {"none":true}
# In  (one word per line):         toggle | next | prev
# It only reads the media info Windows already shows in its volume pop-up; it reads no files and talks to no network.

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
Add-Type -AssemblyName System.Drawing
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$null = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]

$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
	$_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
})[0]

function Await($op, [Type]$type) {
	$task = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
	$null = $task.Wait(4000)
	if (-not $task.IsCompleted) { return $null }
	return $task.Result
}

$manager = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
$dir = Join-Path $env:TEMP 'zenith-media'
$null = New-Item -ItemType Directory -Force -Path $dir
$stdin = New-Object System.IO.StreamReader([Console]::OpenStandardInput())
$pending = $stdin.ReadLineAsync()
$lastKey = ''
$artPath = ''
$artCount = 0

# The cover, cropped to a square and shrunk to 96x96, saved as a PNG the mod can load.
function Save-Art($ref) {
	if ($null -eq $ref) { return '' }
	try {
		$stream = Await ($ref.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
		if ($null -eq $stream) { return '' }
		$net = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
		$img = [System.Drawing.Image]::FromStream($net)
		$side = [Math]::Min($img.Width, $img.Height)
		$bmp = New-Object System.Drawing.Bitmap 96, 96
		$g = [System.Drawing.Graphics]::FromImage($bmp)
		$g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
		$src = New-Object System.Drawing.Rectangle ([int](($img.Width - $side) / 2)), ([int](($img.Height - $side) / 2)), $side, $side
		$g.DrawImage($img, (New-Object System.Drawing.Rectangle 0, 0, 96, 96), $src, [System.Drawing.GraphicsUnit]::Pixel)
		$script:artCount++
		$path = Join-Path $dir ('art-' + ($script:artCount % 4) + '.png')
		$bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
		$g.Dispose(); $bmp.Dispose(); $img.Dispose(); $net.Dispose()
		return $path
	} catch { return '' }
}

while ($true) {
	$session = $null
	try { $session = $manager.GetCurrentSession() } catch {}

	if ($pending.IsCompleted) {
		$cmd = $pending.Result
		if ($null -eq $cmd) { exit }
		if ($null -ne $session) {
			try {
				switch ($cmd.Trim()) {
					'toggle' { $null = Await ($session.TryTogglePlayPauseAsync()) ([bool]) }
					'next' { $null = Await ($session.TrySkipNextAsync()) ([bool]) }
					'prev' { $null = Await ($session.TrySkipPreviousAsync()) ([bool]) }
				}
			} catch {}
		}
		$pending = $stdin.ReadLineAsync()
		Start-Sleep -Milliseconds 150
		continue
	}

	if ($null -eq $session) {
		[Console]::Out.WriteLine('{"none":true}')
	} else {
		try {
			$props = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
			$info = $session.GetPlaybackInfo()
			$time = $session.GetTimelineProperties()
			$playing = $info.PlaybackStatus -eq [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionPlaybackStatus]::Playing
			$pos = $time.Position.TotalMilliseconds
			if ($playing) { $pos += ([DateTimeOffset]::Now - $time.LastUpdatedTime).TotalMilliseconds }
			$dur = ($time.EndTime - $time.StartTime).TotalMilliseconds
			$key = $props.Title + '|' + $props.Artist + '|' + $session.SourceAppUserModelId
			if ($key -ne $lastKey) {
				$lastKey = $key
				$artPath = Save-Art $props.Thumbnail
			}
			$out = [ordered]@{
				title = [string]$props.Title; artist = [string]$props.Artist; album = [string]$props.AlbumTitle
				app = [string]$session.SourceAppUserModelId; playing = $playing
				pos = [long][Math]::Max(0, $pos); dur = [long][Math]::Max(0, $dur); art = $artPath
				canPrev = $info.Controls.IsPreviousEnabled; canNext = $info.Controls.IsNextEnabled
			}
			[Console]::Out.WriteLine(($out | ConvertTo-Json -Compress))
		} catch {
			[Console]::Out.WriteLine('{"none":true}')
		}
	}
	[Console]::Out.Flush()

	# Wait up to half a second, waking at once for a command.
	$null = $pending.Wait(500)
}
