# Zenith media helper for Windows: reports what's playing (Spotify, a browser playing YouTube, any app that shows in
# Windows' media pop-up) and takes play/pause/next/previous commands. Started by the mod and stopped with it.
#
# Out (one JSON object per line):  {"title","artist","album","app","playing","pos","dur","art","canPrev","canNext"}  or  {"none":true}
# In  (one command per line):      toggle | next | prev | vol <0-100>
# Volume is the player app's own slider in the volume mixer, never the whole system's.
# It only reads the media info Windows already shows in its volume pop-up; it reads no files and talks to no network.

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
Add-Type -AssemblyName System.Drawing
try { Add-Type -AssemblyName PresentationCore } catch {}
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$null = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
$null = [Windows.Storage.Streams.DataReader, Windows.Storage.Streams, ContentType = WindowsRuntime]
$null = [Windows.Storage.Streams.IRandomAccessStream, Windows.Storage.Streams, ContentType = WindowsRuntime]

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
		# The stream is often a bare COM object PowerShell can't see the methods of; going through the method itself can.
		$bridge = [System.IO.WindowsRuntimeStreamExtensions].GetMethod('AsStream', [Type[]]@([Windows.Storage.Streams.IRandomAccessStream]))
		$net = $bridge.Invoke($null, [object[]]@($stream))
		$ms = New-Object System.IO.MemoryStream
		$net.CopyTo($ms)
		Close-Quietly $net
		# The comma keeps PowerShell from unrolling the array into thousands of loose objects.
		if ($ms.Length -gt 0) { return , $ms.ToArray() }
	} catch { $script:artError = 'stream: ' + $_.Exception.Message }
	# Windows' own reader. Some apps (Spotify) give a cover whose size reads as 0, so it's read in pieces until it ends.
	$ms2 = New-Object System.IO.MemoryStream
	try {
		$at = [Windows.Storage.Streams.IRandomAccessStream].GetMethod('GetInputStreamAt')
		$reader = New-Object Windows.Storage.Streams.DataReader ($at.Invoke($stream, [object[]]@([uint64]0)))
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

# The player app's own volume (its slider in Windows' volume mixer), through Windows' audio interfaces.
try {
Add-Type -TypeDefinition @"
using System;
using System.Diagnostics;
using System.Runtime.InteropServices;
public static class ZenithVolume {
	[ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")] class Enumerator { }
	[ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
	interface IDeviceEnumerator { int EnumAudioEndpoints(int flow, int state, out IntPtr devices); int GetDefaultAudioEndpoint(int flow, int role, out IDevice device); }
	[ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
	interface IDevice { int Activate(ref Guid iid, int context, IntPtr p, [MarshalAs(UnmanagedType.IUnknown)] out object o); }
	[ComImport, Guid("77AA99A0-1BD6-484F-8BC7-2C654C9A9B6F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
	interface ISessionManager { int GetAudioSessionControl(IntPtr a, int b, out IntPtr c); int GetSimpleAudioVolume(IntPtr a, int b, out IntPtr c); int GetSessionEnumerator(out ISessions sessions); }
	[ComImport, Guid("E2F5BB11-0570-40CA-ACDD-3AA01277DEE8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
	interface ISessions { int GetCount(out int count); int GetSession(int i, out ISession session); }
	[ComImport, Guid("BFB7FF88-7239-4FC9-8FA2-07C950BE9C6D"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
	interface ISession {
		int GetState(out int s); int GetDisplayName(out IntPtr n); int SetDisplayName(IntPtr n, IntPtr c); int GetIconPath(out IntPtr p); int SetIconPath(IntPtr p, IntPtr c);
		int GetGroupingParam(out Guid g); int SetGroupingParam(ref Guid g, IntPtr c); int Register(IntPtr e); int Unregister(IntPtr e);
		int GetSessionIdentifier(out IntPtr id); int GetSessionInstanceIdentifier(out IntPtr id); int GetProcessId(out uint pid);
	}
	[ComImport, Guid("87CE5498-68D6-44E5-9215-6DA47EF883D8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
	interface IVolume { int SetMasterVolume(float level, ref Guid context); int GetMasterVolume(out float level); }

	// Gets (set below 0) or sets every audio session of the app; returns its volume 0-100, or -1 when it has none.
	public static int Use(string app, int set) {
		IDevice device;
		((IDeviceEnumerator)new Enumerator()).GetDefaultAudioEndpoint(0, 1, out device);
		Guid iid = typeof(ISessionManager).GUID;
		object o;
		device.Activate(ref iid, 23, IntPtr.Zero, out o);
		ISessions sessions;
		((ISessionManager)o).GetSessionEnumerator(out sessions);
		int count, result = -1;
		sessions.GetCount(out count);
		for (int i = 0; i < count; i++) {
			ISession s;
			sessions.GetSession(i, out s);
			uint pid;
			s.GetProcessId(out pid);
			string name;
			try { name = Process.GetProcessById((int)pid).ProcessName.ToLowerInvariant(); } catch { continue; }
			if (name.Length < 3 || !app.Contains(name)) continue;
			IVolume v = (IVolume)s;
			if (set >= 0) { Guid context = Guid.Empty; v.SetMasterVolume(Math.Min(set, 100) / 100f, ref context); }
			float level;
			v.GetMasterVolume(out level);
			result = (int)Math.Round(level * 100);
		}
		return result;
	}
}
"@
} catch {}

function Use-Volume($session, [int]$set) {
	if ($null -eq $session) { return -1 }
	$app = ([string]$session.SourceAppUserModelId).ToLowerInvariant()
	# Firefox names itself with a code instead of its name.
	if ($app -match '^[0-9a-f]{16}$') { $app = 'firefox' }
	try { return [ZenithVolume]::Use($app, $set) } catch { return -1 }
}

while ($true) {
	$session = $null
	try { $session = $manager.GetCurrentSession() } catch {}

	if ($pending.IsCompleted) {
		$cmd = $pending.Result
		if ($null -eq $cmd) { exit }
		if ($null -ne $session) {
			try {
				if ($cmd -match '^vol (\d+)') { $null = Use-Volume $session ([int]$Matches[1]) }
				else { switch ($cmd.Trim()) {
					'toggle' { $null = Await ($session.TryTogglePlayPauseAsync()) ([bool]) }
					'next' { $null = Await ($session.TrySkipNextAsync()) ([bool]) }
					'prev' { $null = Await ($session.TrySkipPreviousAsync()) ([bool]) }
				} }
			} catch {}
		}
		$pending = $stdin.ReadLineAsync()
		if ($cmd -notmatch '^vol ') { Start-Sleep -Milliseconds 150 }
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
				canPrev = $info.Controls.IsPreviousEnabled; canNext = $info.Controls.IsNextEnabled; artError = $artError; vol = (Use-Volume $session -1)
			}
			# Plain ASCII on the wire: the console's own encoding turns Japanese and other letters into ?, so every one goes as a \u escape.
			$json = $out | ConvertTo-Json -Compress
			$json = [regex]::Replace($json, '[^\x00-\x7F]', { param($m) '\u{0:x4}' -f [int][char]$m.Value })
			[Console]::Out.WriteLine($json)
		} catch {
			[Console]::Out.WriteLine('{"none":true}')
		}
	}
	[Console]::Out.Flush()

	# Wait up to half a second, waking at once for a command.
	$null = $pending.Wait(500)
}
