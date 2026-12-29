# Building NordRegen

The supported release build uses Maven 3.9+ and JDK 25 on Windows, Linux or macOS.
Set JAVA_HOME to your own JDK 25 installation and put Maven on PATH. No live server
folder, private configuration, prebuilt old plugin, or machine-specific path is required.

## Build

From this project's root, run `mvn clean verify`, or on PowerShell run
`./build.ps1`. The wrapper accepts `-MavenCommand /path/to/mvn`.
The JAR is `target/NordRegen-2.0.3.jar`.


Only plugin metadata resources are filtered for the release version. Configuration
templates are copied unchanged. API libraries are provided by Paper and
are not bundled. Builds use Paper API 26.2 build 129 and JDK 25.

## Server settings

Install the JAR on a stopped server, start it to create its default files, then
configure your own server values. Do not publish installed config files or player
stores. Existing configuration must be backed up and reviewed before updating.
No deployment or server configuration change is performed by the build.

## GitHub Actions

Pushes to `main` and manual runs build and verify the project. Download the binaries and `SHA256SUMS.txt` from the Actions run for seven days.

Increase the root `pom.xml` version (X.Y.Z) and push to `main` to publish automatically. CI compares the version with the commit before the entire push. After a successful build and checksum verification, it tags the tested commit as `vX.Y.Z` and publishes a GitHub Release.

Unchanged or lower versions and manual builds do not publish. You can still push a matching version tag manually. Existing tags and releases are never overwritten.
