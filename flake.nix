{
  description = "Java Photo Carousel with GTK4 Layer Shell desktop host";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs = { self, nixpkgs }:
    let
      system = "x86_64-linux";
      pkgs = import nixpkgs { inherit system; };

      pythonWithGtk = pkgs.python3.withPackages (pythonPackages: [
        pythonPackages.pygobject3
      ]);

      gtkRuntime = pkgs.lib.makeLibraryPath [
        pkgs.gtk4
        pkgs.gtk4-layer-shell
        pkgs.glib
        pkgs.gobject-introspection
      ];
    in {
      devShells.${system}.default = pkgs.mkShell {
        packages = with pkgs; [
          jdk21
          maven
          pythonWithGtk
          gtk4
          gtk4-layer-shell
          glib
          gobject-introspection
        ];

        shellHook = ''
          export GI_TYPELIB_PATH="${pkgs.gtk4}/lib/girepository-1.0:${pkgs.gtk4-layer-shell}/lib/girepository-1.0''${GI_TYPELIB_PATH:+:$GI_TYPELIB_PATH}"
          export CAROUSEL_GTK_LIBRARY_PATH="${gtkRuntime}"
          echo "Photo Carousel Java + GTK Layer Shell environment"
          echo "Java:"
          java -version
        '';
      };
    };
}
