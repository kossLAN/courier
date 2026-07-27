{
  description = "android-mail development environment";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs =
    { self, nixpkgs }:
    let
      systems = [
        "x86_64-linux"
        "aarch64-linux"
        "x86_64-darwin"
        "aarch64-darwin"
      ];
      forAllSystems = nixpkgs.lib.genAttrs systems;
    in
    {
      devShells = forAllSystems (
        system:
        let
          pkgs = import nixpkgs {
            inherit system;
            config = {
              allowUnfree = true;
              android_sdk.accept_license = true;
            };
          };

          # Keep in sync with build-logic conventions (compileSdk = 36) and
          # gradle/libs.versions.toml. Bytecode still targets Java 17 via the
          # conventions; JDK 21 is the runtime (Paparazzi 2.x requires it).
          buildToolsVersion = "36.0.0";
          platformVersion = "36";
          jdk = pkgs.jdk21;

          # Google ships no linux-aarch64 emulator binaries.
          emulatorSupported = system != "aarch64-linux";
          emulatorAbi = if pkgs.stdenv.hostPlatform.isAarch64 then "arm64-v8a" else "x86_64";

          androidComposition = pkgs.androidenv.composeAndroidPackages {
            buildToolsVersions = [ buildToolsVersion ];
            platformVersions = [ platformVersion ];
            includeEmulator = emulatorSupported;
            includeSystemImages = emulatorSupported;
            systemImageTypes = [ "google_apis" ];
            abiVersions = [ emulatorAbi ];
          };

          sdkRoot = "${androidComposition.androidsdk}/libexec/android-sdk";
        in
        {
          default = pkgs.mkShell {
            packages = [
              androidComposition.androidsdk
              jdk
            ];

            JAVA_HOME = jdk.home;
            ANDROID_HOME = sdkRoot;
            ANDROID_SDK_ROOT = sdkRoot;

            # AGP downloads a glibc-linked aapt2 from Google's maven repo that
            # cannot execute on NixOS; point it at the Nix-packaged binary.
            GRADLE_OPTS = "-Dorg.gradle.project.android.aapt2FromMavenOverride=${sdkRoot}/build-tools/${buildToolsVersion}/aapt2";
          };
        }
      );
    };
}
