namespace _12.Core.Adapters;

public sealed class AdapterRegistry
{
    private readonly Dictionary<string, IProjectAdapter> _adapters = new(StringComparer.OrdinalIgnoreCase);

    public void Register(IProjectAdapter adapter)
    {
        ArgumentNullException.ThrowIfNull(adapter);
        if (string.IsNullOrWhiteSpace(adapter.TargetType)) throw new ArgumentException("Adapter target type cannot be empty.", nameof(adapter));
        if (!_adapters.TryAdd(adapter.TargetType, adapter)) throw new InvalidOperationException($"An adapter for '{adapter.TargetType}' is already registered.");
    }

    public bool TryGet(string targetType, out IProjectAdapter? adapter) => _adapters.TryGetValue(targetType, out adapter);
    public IReadOnlyCollection<string> RegisteredTargets => _adapters.Keys.ToArray();
}
