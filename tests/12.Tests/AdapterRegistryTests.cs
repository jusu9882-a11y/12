using _12.Core.Adapters;
using Xunit;

namespace _12.Tests;

public sealed class AdapterRegistryTests
{
    [Fact]
    public void RegistersAdapterByTargetType()
    {
        var registry = new AdapterRegistry();
        registry.Register(new TestAdapter());
        Assert.True(registry.TryGet("sample", out var adapter));
        Assert.IsType<TestAdapter>(adapter);
    }

    [Fact]
    public void RejectsDuplicateTargetTypes()
    {
        var registry = new AdapterRegistry();
        registry.Register(new TestAdapter());
        Assert.Throws<InvalidOperationException>(() => registry.Register(new TestAdapter()));
    }

    private sealed class TestAdapter : IProjectAdapter
    {
        public string TargetType => "sample";
        public Task<ProjectValidationResult> ValidateAsync(ProjectContext context, CancellationToken cancellationToken) => throw new NotImplementedException();
        public Task<BuildResult> BuildAsync(BuildRequest request, IProgress<BuildOutput>? output, CancellationToken cancellationToken) => throw new NotImplementedException();
        public Task<DeployResult> DeployAsync(DeployRequest request, CancellationToken cancellationToken) => throw new NotImplementedException();
        public Task<IReadOnlyList<DeviceInfo>> GetDevicesAsync(CancellationToken cancellationToken) => throw new NotImplementedException();
        public Task CleanAsync(ProjectContext context, CancellationToken cancellationToken) => throw new NotImplementedException();
    }
}
