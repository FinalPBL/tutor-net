package main

import (
	"runtime/debug"
	"testing"
)

func fixture(path string) *debug.BuildInfo {
	return &debug.BuildInfo{GoVersion: "go1.26.10", Main: debug.Module{Path: path}, Deps: []*debug.Module{
		{Path: "github.com/klauspost/compress", Version: "v1.18.7"},
		{Path: "golang.org/x/net", Version: "v0.62.0"},
		{Path: "github.com/go-jose/go-jose/v4", Version: "v4.1.6"},
	}}
}

func TestRejectsVulnerableToolchain(t *testing.T) {
	info := fixture("github.com/minio/minio")
	info.GoVersion = "go1.26.8"
	if checkBuild(info) == nil {
		t.Fatal("vulnerable stdlib accepted")
	}
}

func TestRejectsEachVulnerableModule(t *testing.T) {
	for i, old := range []string{"v1.18.5", "v0.58.0", "v4.1.4"} {
		info := fixture("github.com/minio/minio")
		info.Deps[i].Version = old
		if checkBuild(info) == nil {
			t.Fatalf("vulnerable %s accepted", info.Deps[i].Path)
		}
	}
}

func TestChecksEffectiveReplacement(t *testing.T) {
	info := fixture("github.com/minio/minio")
	info.Deps[0].Replace = &debug.Module{Path: "github.com/klauspost/compress", Version: "v1.18.5"}
	if checkBuild(info) == nil {
		t.Fatal("vulnerable replacement accepted behind patched declared version")
	}
}

func TestAcceptsPatchedServerAndClient(t *testing.T) {
	for _, path := range []string{"github.com/minio/minio", "github.com/minio/mc"} {
		info := fixture(path)
		if path == "github.com/minio/mc" {
			info.Deps = info.Deps[:2]
		}
		if err := checkBuild(info); err != nil {
			t.Fatal(err)
		}
	}
	info := fixture("github.com/minio/minio")
	info.Deps[0].Version = "v1.18.10"
	if err := checkBuild(info); err != nil {
		t.Fatal("numeric patch comparison rejected newer fixed release:", err)
	}
}

func TestRejectsMissingIdentityAndDependency(t *testing.T) {
	info := fixture("unexpected/module")
	if checkBuild(info) == nil {
		t.Fatal("unknown executable accepted")
	}
	info = fixture("github.com/minio/minio")
	info.Deps = info.Deps[:2]
	if checkBuild(info) == nil {
		t.Fatal("server jose dependency missing without rejection")
	}
}
