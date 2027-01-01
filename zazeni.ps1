# Zazene celotno aplikacijo, vsak del v svojem oknu: C# streznik, zaledje in vmesnik.
# Uporaba:  .\zazeni.ps1     nato odpri http://localhost:5173
$koren = $PSScriptRoot
if (-not (Test-Path "$koren\frontend\node_modules")) {
    npm install --prefix "$koren\frontend"
}
Start-Process dotnet -WorkingDirectory $koren -ArgumentList 'run', '--project', 'pipe-server'
Start-Process cmd -WorkingDirectory "$koren\backend" -ArgumentList '/k', '.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=web'
Start-Process cmd -WorkingDirectory "$koren\frontend" -ArgumentList '/k', 'npm run dev -- --open'
