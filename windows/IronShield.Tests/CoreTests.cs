using IronShield.Core;
using Xunit;

namespace IronShield.Tests;

public class CoreTests
{
    [Fact]
    public void Blocklist_Blocks_Adult_Domains_And_Allows_Safe_Words()
    {
        Assert.True(BlocklistEngine.ShouldBlockDomain("pornhub.com").Blocked);
        Assert.True(BlocklistEngine.ShouldBlockDomain("de.xvideos.com").Blocked);
        Assert.True(BlocklistEngine.ShouldBlockDomain("site.xxx").Blocked);

        Assert.False(BlocklistEngine.ShouldBlockDomain("google.com").Blocked);
        Assert.False(BlocklistEngine.ShouldBlockDomain("essex.gov.uk").Blocked);
        Assert.False(BlocklistEngine.ShouldBlockDomain("classiccars.de").Blocked);
    }

    [Fact]
    public void HoldTimer_Enforces_Five_Minute_Minimum_And_Resets_On_Cancel()
    {
        var ctrl = new HoldTimerController(10);
        Assert.Equal(300_000, ctrl.RequiredDurationMs);

        ctrl.OnPressStart(1_000);
        Assert.False(ctrl.OnTick(151_000));
        ctrl.OnCancel("Maustaste losgelassen");
        Assert.False(ctrl.IsHolding);
        Assert.Equal(0, ctrl.CurrentElapsedMs);
        Assert.Equal(1, ctrl.ResetCount);

        ctrl.OnPressStart(500_000);
        Assert.False(ctrl.OnTick(799_999));
        Assert.True(ctrl.OnTick(800_000));
        Assert.True(ctrl.IsCompleted);
    }

    [Fact]
    public void ShieldState_Enforces_AlwaysOn_Tamper_Lock()
    {
        var tmpFile = Path.Combine(Path.GetTempPath(), $"ironshield_test_{Guid.NewGuid():N}.json");
        try
        {
            var mgr = new ShieldStateManager(tmpFile);
            Assert.False(mgr.SetTamperProtectionEnabled(false));
            Assert.True(mgr.Snapshot().IsTamperProtectionEnabled);

            Assert.True(mgr.Snapshot().IsSafeSearchEnabled);
            mgr.ActivateProtection();
            Assert.False(mgr.SetSafeSearchEnabled(false));
            Assert.True(mgr.Snapshot().IsSafeSearchEnabled);
        }
        finally
        {
            if (File.Exists(tmpFile)) File.Delete(tmpFile);
        }
    }
}
