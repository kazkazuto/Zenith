# Zenith media helper for Windows: reports what's playing (Spotify, a browser playing YouTube, any app that shows in
# Windows' media pop-up) and takes play/pause/next/previous commands. Started by the mod and stopped with it.
#
# Out (one JSON object per line):  {"title","artist","album","app","playing","pos","dur","art","canPrev","canNext"}  or  {"none":true}
# In  (one word per line):         toggle | next | prev
# It only reads the media info Windows already shows in its volume pop-up; it reads no files and talks to no network.

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
Add-Type -AssemblyName System.Drawing
try { Add-Type -AssemblyName PresentationCore } catch {}
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$null = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
$null = [Windows.Storage.Streams.DataReader, Windows.Storage.Streams, ContentType = WindowsRuntime]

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
$artTries = 0
$artError = ''
# Covers left from an earlier game.
Get-ChildItem $dir -Filter 'art-*.png' -ErrorAction SilentlyContinue | Remove-Item -ErrorAction SilentlyContinue

# Windows' own objects (streams, readers) often come through as plain COM objects with no Dispose method, so closing
# them must never stop the cover from being read.
function Close-Quietly($o) {
	if ($null -eq $o) { return }
	try { $o.Dispose(); return } catch {}
	try { $o.Close() } catch {}
	try { [void][System.Runtime.InteropServices.Marshal]::ReleaseComObject($o) } catch {}
}

# The cover's bytes: through .NET's stream bridge, or (if that's missing) Windows' own DataReader.
function Read-Bytes($stream) {
	try {
		$net = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
		$ms = New-Object System.IO.MemoryStream
		$net.CopyTo($ms)
		Close-Quietly $net
		# The comma keeps PowerShell from unrolling the array into thousands of loose objects.
		if ($ms.Length -gt 0) { return , $ms.ToArray() }
	} catch { $script:artError = 'stream: ' + $_.Exception.Message }
	# Windows' own reader. Some apps (Spotify) give a cover whose size reads as 0, so it's read in pieces until it ends.
	$ms2 = New-Object System.IO.MemoryStream
	try {
		$reader = New-Object Windows.Storage.Streams.DataReader ($stream.GetInputStreamAt(0))
		$reader.InputStreamOptions = [Windows.Storage.Streams.InputStreamOptions]::Partial
		for ($i = 0; $i -lt 256; $i++) {
			$n = Await ($reader.LoadAsync(65536)) ([uint32])
			if ($null -eq $n -or $n -eq 0) { break }
			$chunk = New-Object byte[] $n
			$reader.ReadBytes($chunk)
			$ms2.Write($chunk, 0, $chunk.Length)
		}
		Close-Quietly $reader
	} catch { $script:artError = 'reader: ' + $_.Exception.Message }
	if ($ms2.Length -eq 0) { return $null }
	return , $ms2.ToArray()
}

# The cover, cropped to a square and shrunk to 96x96, saved as a PNG the mod can load. Each cover gets a new name, and
# the one before is deleted.
function Save-Art($ref) {
	if ($null -eq $ref) { $script:artError = 'no cover yet'; return '' }
	$script:artError = ''
	try {
		$stream = Await ($ref.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
		if ($null -eq $stream) { $script:artError = 'cover did not open'; return '' }
		$bytes = Read-Bytes $stream
		Close-Quietly $stream
		if ($null -eq $bytes -or $bytes.Length -eq 0) { if (-not $script:artError) { $script:artError = 'cover was empty' }; return '' }
		[byte[]]$bytes = $bytes
		$script:artCount++
		$path = Join-Path $dir ('art-' + $PID + '-' + $script:artCount + '.png')
		$img = $null
		try { $img = [System.Drawing.Image]::FromStream((New-Object System.IO.MemoryStream (, $bytes))) } catch {}
		if ($null -ne $img) {
			$side = [Math]::Min($img.Width, $img.Height)
			$bmp = New-Object System.Drawing.Bitmap 96, 96
			$g = [System.Drawing.Graphics]::FromImage($bmp)
			$g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
			$src = New-Object System.Drawing.Rectangle ([int](($img.Width - $side) / 2)), ([int](($img.Height - $side) / 2)), $side, $side
			$g.DrawImage($img, (New-Object System.Drawing.Rectangle 0, 0, 96, 96), $src, [System.Drawing.GraphicsUnit]::Pixel)
			$bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
			$g.Dispose(); $bmp.Dispose(); $img.Dispose()
		} else {
			# Formats the old decoder can't read (WebP, used by many websites' covers) go through Windows' own image codecs.
			$frame = [System.Windows.Media.Imaging.BitmapDecoder]::Create((New-Object System.IO.MemoryStream (, $bytes)), [System.Windows.Media.Imaging.BitmapCreateOptions]::PreservePixelFormat, [System.Windows.Media.Imaging.BitmapCacheOption]::OnLoad).Frames[0]
			$side = [Math]::Min($frame.PixelWidth, $frame.PixelHeight)
			$crop = New-Object System.Windows.Media.Imaging.CroppedBitmap $frame, (New-Object System.Windows.Int32Rect ([int](($frame.PixelWidth - $side) / 2)), ([int](($frame.PixelHeight - $side) / 2)), $side, $side)
			$scaled = New-Object System.Windows.Media.Imaging.TransformedBitmap $crop, (New-Object System.Windows.Media.ScaleTransform (96.0 / $side), (96.0 / $side))
			$enc = New-Object System.Windows.Media.Imaging.PngBitmapEncoder
			$enc.Frames.Add([System.Windows.Media.Imaging.BitmapFrame]::Create($scaled))
			$fs = [System.IO.File]::Create($path)
			$enc.Save($fs)
			$fs.Close()
		}
		if ($script:artPath -and (Test-Path $script:artPath)) { Remove-Item $script:artPath -ErrorAction SilentlyContinue }
		$script:artError = ''
		return $path
	} catch {
		$script:artError = $_.Exception.Message
		return ''
	}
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
				$artTries = 0
				$artPath = ''
			}
			# Apps often name the new song a moment before its cover is ready: keep trying for a while (about ten seconds).
			if ($artPath -eq '' -and $artTries -lt 20) {
				$artTries++
				$got = Save-Art $props.Thumbnail
				if ($got -ne '') { $artPath = $got }
			}
			$out = [ordered]@{
				title = [string]$props.Title; artist = [string]$props.Artist; album = [string]$props.AlbumTitle
				app = [string]$session.SourceAppUserModelId; playing = $playing
				pos = [long][Math]::Max(0, $pos); dur = [long][Math]::Max(0, $dur); art = $artPath
				canPrev = $info.Controls.IsPreviousEnabled; canNext = $info.Controls.IsNextEnabled; artError = $artError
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
