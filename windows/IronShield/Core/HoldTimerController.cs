namespace IronShield.Core;

/// <summary>
/// Enforces a strict minimum 5-minute (300s) continuous hold-to-unlock timer.
/// Any release, cursor exit, or window focus loss immediately resets progress to 00:00.
/// </summary>
public sealed class HoldTimerController
{
    public const int MinHoldSeconds = 300;
    public const int MaxHoldSeconds = 1800;

    public long RequiredDurationMs { get; }
    public bool IsHolding { get; private set; }
    public bool IsCompleted { get; private set; }
    public long HoldStartMs { get; private set; }
    public long CurrentElapsedMs { get; private set; }
    public string? LastResetReason { get; private set; }
    public int ResetCount { get; private set; }

    public HoldTimerController(int requiredDurationSeconds = MinHoldSeconds)
    {
        var clamped = Math.Clamp(requiredDurationSeconds, MinHoldSeconds, MaxHoldSeconds);
        RequiredDurationMs = clamped * 1000L;
    }

    public void OnPressStart(long nowMs)
    {
        if (IsCompleted) return;
        IsHolding = true;
        HoldStartMs = nowMs;
        CurrentElapsedMs = 0;
        LastResetReason = null;
    }

    public bool OnTick(long nowMs)
    {
        if (!IsHolding || IsCompleted) return IsCompleted;
        var elapsed = Math.Max(0, nowMs - HoldStartMs);
        CurrentElapsedMs = Math.Min(elapsed, RequiredDurationMs);
        if (elapsed >= RequiredDurationMs)
        {
            IsCompleted = true;
            IsHolding = false;
            return true;
        }
        return false;
    }

    public void OnCancel(string reason)
    {
        if (IsCompleted) return;
        if (IsHolding)
        {
            ResetCount++;
            LastResetReason = reason;
        }
        IsHolding = false;
        HoldStartMs = 0;
        CurrentElapsedMs = 0;
    }

    public float Progress =>
        Math.Clamp((float)CurrentElapsedMs / RequiredDurationMs, 0f, 1f);

    public long RemainingMs =>
        Math.Max(0, RequiredDurationMs - CurrentElapsedMs);

    public string FormattedRemaining()
    {
        var totalSec = Math.Max(0, (RemainingMs + 999) / 1000);
        var mins = totalSec / 60;
        var secs = totalSec % 60;
        return $"{mins:00}:{secs:00}";
    }

    public string MotivationalPrompt()
    {
        var elapsedSec = CurrentElapsedMs / 1000;
        if (!IsHolding)
            return $"Halte die Maustaste ununterbrochen für {RequiredDurationMs / 60_000} Minuten gedrückt. Loslassen setzt sofort auf 00:00 zurück.";

        return elapsedSec switch
        {
            < 30 => "Bleib ruhig. Atme tief durch – warum wolltest du Iron Shield eigentlich aktivieren?",
            < 90 => "Ein Impuls dauert meist nur wenige Minuten. Lass los und schütze deine Ziele.",
            < 150 => "Du hast es schon so weit geschafft. Ist dieser Moment es wirklich wert?",
            < 210 => "Halbzeit überschritten. Jeder Moment, in dem du loslässt, ist ein Sieg für deine Disziplin.",
            < 270 => "Letzte Chance: Lass los und bleib geschützt!",
            _ => "Fast abgelaufen. Überlege ein letztes Mal, ob du wirklich entsperren willst."
        };
    }
}
