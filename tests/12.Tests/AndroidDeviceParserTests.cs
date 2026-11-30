using _12.Adapters.Android;
using Xunit;

namespace _12.Tests;

public sealed class AndroidDeviceParserTests
{
    [Fact]
    public void ParsesAuthorizedAndUnauthorizedDevices()
    {
        const string output = "List of devices attached\nR58M123 device product:a12 model:SM_A125F device:a12 transport_id:1\nemulator-5554 unauthorized usb:1-2\n";
        var devices = AndroidAdapter.ParseDevices(output);
        Assert.Equal(2, devices.Count);
        Assert.Equal("R58M123", devices[0].Id);
        Assert.Equal("SM_A125F", devices[0].Name);
        Assert.Equal("device", devices[0].State);
        Assert.Equal("unauthorized", devices[1].State);
    }
}
