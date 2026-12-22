const std = @import("std");

pub fn build(b: *std.Build) void {
    const target = b.standardTargetOptions(.{});
    const optimize = b.standardOptimizeOption(.{});

    const options = b.addOptions();
    // The Zig that compiles zjar is the Zig that later compiles LLVM IR.
    options.addOption([]const u8, "zig_exe", b.graph.zig_exe);

    const root_module = b.createModule(.{
        .root_source_file = b.path("src/main.zig"),
        .target = target,
        .optimize = optimize,
    });
    root_module.addOptions("build_options", options);
    // A test compares the documented instruction list with the opcode table.
    root_module.addAnonymousImport("support.md", .{ .root_source_file = b.path("docs/support.md") });
    root_module.addAnonymousImport("matrix.md", .{ .root_source_file = b.path("docs/matrix.md") });

    const exe = b.addExecutable(.{ .name = "zjar", .root_module = root_module });
    b.installArtifact(exe);

    const run_cmd = b.addRunArtifact(exe);
    run_cmd.step.dependOn(b.getInstallStep());
    run_cmd.addPassthruArgs();
    b.step("run", "Run zjar").dependOn(&run_cmd.step);

    const tests = b.addTest(.{ .root_module = root_module });
    b.step("test", "Run unit tests").dependOn(&b.addRunArtifact(tests).step);
}
