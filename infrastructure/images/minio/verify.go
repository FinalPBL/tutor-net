package main

import (
	"debug/buildinfo"
	"fmt"
	"go/version"
	"os"
	"runtime/debug"
	"strings"
)

var floors = map[string]string{
	"github.com/go-jose/go-jose/v4": "v4.1.6",
	"github.com/klauspost/compress": "v1.18.7",
	"golang.org/x/net":              "v0.62.0",
}

func checkBuild(info *debug.BuildInfo) error {
	if info.Main.Path != "github.com/minio/minio" && info.Main.Path != "github.com/minio/mc" {
		return fmt.Errorf("unexpected main module %q", info.Main.Path)
	}
	if !version.IsValid(info.GoVersion) || version.Compare(info.GoVersion, "go1.26.10") < 0 {
		return fmt.Errorf("unpatched toolchain %s", info.GoVersion)
	}
	seen := map[string]bool{}
	for _, dep := range info.Deps {
		minimum, watched := floors[dep.Path]
		if !watched {
			continue
		}
		effective := dep
		if dep.Replace != nil {
			effective = dep.Replace
		}
		// Stable vX.Y.Z module releases have the same numeric ordering as Go versions.
		got := "go" + strings.TrimPrefix(effective.Version, "v")
		if effective.Path != dep.Path || !strings.HasPrefix(effective.Version, "v") || strings.ContainsAny(effective.Version, "-+") ||
			len(strings.Split(effective.Version, ".")) != 3 || !version.IsValid(got) || version.Compare(got, "go"+minimum[1:]) < 0 {
			return fmt.Errorf("%s resolves to %s %s; need at least %s", dep.Path, effective.Path, effective.Version, minimum)
		}
		seen[dep.Path] = true
	}
	for path := range floors {
		if path == "github.com/go-jose/go-jose/v4" && info.Main.Path == "github.com/minio/mc" {
			continue
		}
		if !seen[path] {
			return fmt.Errorf("expected linked module missing: %s", path)
		}
	}
	return nil
}

func main() {
	if len(os.Args) != 3 {
		fmt.Fprintln(os.Stderr, "usage: verify <minio-binary> <mc-binary>")
		os.Exit(1)
	}
	seen := map[string]bool{}
	for _, path := range os.Args[1:] {
		info, err := buildinfo.ReadFile(path)
		if err == nil {
			err = checkBuild(info)
		}
		if err != nil {
			fmt.Fprintf(os.Stderr, "FAIL %s: %v\n", path, err)
			os.Exit(1)
		}
		seen[info.Main.Path] = true
		fmt.Printf("PASS %s: %s\n", info.Main.Path, info.GoVersion)
		for _, dep := range info.Deps {
			if _, watched := floors[dep.Path]; watched {
				effective := dep
				if dep.Replace != nil {
					effective = dep.Replace
				}
				fmt.Printf("  %s %s\n", effective.Path, effective.Version)
			}
		}
	}
	if !seen["github.com/minio/minio"] || !seen["github.com/minio/mc"] {
		fmt.Fprintln(os.Stderr, "both server and client must be verified")
		os.Exit(1)
	}
}
