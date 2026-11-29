{
  description = "Java COSMIC Desktop Photo Carousel";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs = { self, nixpkgs }:
    let
      system = "x86_64-linux";
      pkgs = import nixpkgs { inherit system; };

    in {
      devShells.${system}.default = pkgs.mkShell {

        packages = with pkgs; [
          jdk21
          maven
          gtk4
          gtk4-layer-shell
          glib
        ];

        shellHook = ''
          export LD_LIBRARY_PATH="${
            pkgs.lib.makeLibraryPath [
              pkgs.gtk4
              pkgs.gtk4-layer-shell
              pkgs.glib
            ]
          }:$LD_LIBRARY_PATH"

          echo "DesktopCarousel Java environment"
          java -version
          mvn -version
        '';
      };
    };
}
