# Generate the original TV launcher artwork. No external image assets or fonts shipped.
Add-Type -AssemblyName System.Drawing
$dest=Join-Path $PSScriptRoot '../app/src/main/res/drawable-xhdpi'
foreach($banner in @($false,$true)) {
    $w=if($banner){320}else{96};$h=if($banner){180}else{96}
    $b=[Drawing.Bitmap]::new($w,$h);$g=[Drawing.Graphics]::FromImage($b);$g.SmoothingMode='AntiAlias';$g.TextRenderingHint='AntiAliasGridFit'
    $g.Clear([Drawing.ColorTranslator]::FromHtml('#162630'));$gold=[Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml('#FFD48A'));$white=[Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml('#F7F4ED'))
    if($banner){$g.TranslateTransform(15,40)};$pen=[Drawing.Pen]::new($gold,5);$g.DrawRectangle($pen,12,23,72,48);$g.DrawLine($pen,34,80,62,80);$g.FillPolygon($gold,[Drawing.Point[]]@([Drawing.Point]::new(40,33),[Drawing.Point]::new(62,47),[Drawing.Point]::new(40,61)))
    if($banner){$g.ResetTransform();$font=[Drawing.Font]::new('Microsoft YaHei',30,[Drawing.FontStyle]::Bold,[Drawing.GraphicsUnit]::Pixel);$g.DrawString('客厅影院',$font,$white,115,52);$small=[Drawing.Font]::new('Microsoft YaHei',19,[Drawing.GraphicsUnit]::Pixel);$g.DrawString('电 视 版',$small,$gold,118,100);$font.Dispose();$small.Dispose()};$name=if($banner){'banner'}else{'icon'};$b.Save((Join-Path $dest "$name.png"),[Drawing.Imaging.ImageFormat]::Png);$g.Dispose();$b.Dispose();$pen.Dispose();$gold.Dispose();$white.Dispose()
}

