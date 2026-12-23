using System.Diagnostics;
using System.Drawing;
using System.Windows.Forms;
using IronShield.Core;
using IronShield.Services;

namespace IronShield.UI;

public sealed class MainForm : Form
{
    private readonly ShieldStateManager _state;
    private readonly WindowsGuardEngine _guard;
    private readonly NotifyIcon _trayIcon;
    private readonly System.Windows.Forms.Timer _uiTimer;

    // Navigation & Pages
    private readonly Panel _contentHost;
    private readonly Button[] _navButtons = new Button[4];
    private int _activeTab;

    // Dashboard controls
    private Label _heroStatusLabel = null!;
    private Label _heroSubLabel = null!;
    private Label _statBlockedLbl = null!;
    private Label _statAppsLbl = null!;
    private Label _statHoldLbl = null!;
    private Label _lastBlockedLbl = null!;
    private Button _primaryActionBtn = null!;
    private Panel _adminBanner = null!;
    private Label _adminBannerLbl = null!;
    private Label _tamperBadgeLbl = null!;

    // App Blocker controls
    private ListBox _blockedAppsList = null!;
    private TextBox _appInput = null!;
    private ComboBox _runningAppsCombo = null!;

    // Filter controls
    private CheckBox _chkHostsDns = null!;
    private CheckBox _chkSafeSearch = null!;
    private CheckBox _chkBrowser = null!;
    private CheckBox _chkIncognito = null!;
    private CheckBox _chkTamper = null!;
    private ComboBox _dnsCombo = null!;
    private ListBox _customDomainsList = null!;
    private TextBox _domainInput = null!;
    private ListBox _customKeywordsList = null!;
    private TextBox _keywordInput = null!;

    // Hardcore controls
    private Label _hardcoreBannerLbl = null!;
    private ComboBox _holdMinutesCombo = null!;
    private Button _uninstallBtn = null!;

    // Update controls
    private Label _updateStatusLbl = null!;
    private Button _updateBtn = null!;
    private bool _updateInProgress;

    private bool _suppressCheckEvents;
    private bool _allowExit;

    public MainForm(ShieldStateManager state, bool startMinimized)
    {
        _state = state;

        Text = "Iron Shield";
        Size = new Size(860, 680);
        MinimumSize = new Size(760, 600);
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = ShieldPalette.Background;
        ForeColor = ShieldPalette.TextPrimary;
        Font = new Font("Segoe UI", 10F);

        _trayIcon = new NotifyIcon
        {
            Icon = SystemIcons.Shield,
            Text = "Iron Shield – 18+ Blocker & Schutz aktiv",
            Visible = true
        };
        var trayMenu = new ContextMenuStrip();
        trayMenu.Items.Add("Iron Shield öffnen", null, (_, _) => ShowFromTray());
        _trayIcon.ContextMenuStrip = trayMenu;
        _trayIcon.DoubleClick += (_, _) => ShowFromTray();

        // Sidebar navigation
        var sidebar = new Panel
        {
            Dock = DockStyle.Left,
            Width = 190,
            BackColor = ShieldPalette.Surface
        };
        var brandLbl = new Label
        {
            Text = "IRON SHIELD",
            ForeColor = ShieldPalette.Crimson,
            Font = new Font("Segoe UI", 15F, FontStyle.Bold),
            Location = new Point(18, 22),
            Size = new Size(160, 32)
        };
        var brandSub = new Label
        {
            Text = $"Windows v{AutoUpdater.CurrentVersionString}",
            ForeColor = ShieldPalette.TextMuted,
            Font = new Font("Segoe UI", 9F),
            Location = new Point(20, 52),
            Size = new Size(150, 20)
        };
        sidebar.Controls.AddRange([brandLbl, brandSub]);

        string[] tabNames = ["Schutz", "Extra App-Blocker", "18+ Filter", "Hardcore"];
        for (int i = 0; i < tabNames.Length; i++)
        {
            var idx = i;
            var btn = new Button
            {
                Text = "  " + tabNames[i],
                TextAlign = ContentAlignment.MiddleLeft,
                FlatStyle = FlatStyle.Flat,
                Font = new Font("Segoe UI", 10.5F, FontStyle.Bold),
                Size = new Size(166, 44),
                Location = new Point(12, 96 + i * 52),
                Cursor = Cursors.Hand
            };
            btn.FlatAppearance.BorderSize = 0;
            btn.Click += (_, _) => SwitchTab(idx);
            _navButtons[i] = btn;
            sidebar.Controls.Add(btn);
        }

        _contentHost = new Panel
        {
            Dock = DockStyle.Fill,
            BackColor = ShieldPalette.Background,
            Padding = new Padding(20)
        };

        Controls.Add(_contentHost);
        Controls.Add(sidebar);

        _guard = new WindowsGuardEngine(_state, evt =>
        {
            if (IsDisposed) return;
            BeginInvoke(() =>
            {
                using var overlay = new BlockedOverlayForm(evt);
                overlay.ShowDialog(this);
            });
        });

        SwitchTab(0);
        RefreshAllUi();

        // Always purge any leftover ForceYouTubeRestrict registry policies & sync hosts/DNS
        var initialCfg = _state.Snapshot();
        Task.Run(() =>
        {
            HostsAndDnsGuard.PurgeYouTubeRestrictPolicies();
            if (initialCfg.IsProtectionActive && initialCfg.IsHostsDnsFilterEnabled)
            {
                HostsAndDnsGuard.ApplyHostsBlock(initialCfg.CustomDomains, initialCfg.IsSafeSearchEnabled);
                HostsAndDnsGuard.ApplyFamilyDns(initialCfg.DnsProvider, initialCfg.IsSafeSearchEnabled);
            }
        });
        _guard.Start();
        StartAutoUpdateLoop();

        _uiTimer = new System.Windows.Forms.Timer { Interval = 1000 };
        _uiTimer.Tick += (_, _) => RefreshDynamicLabels();
        _uiTimer.Start();

        // Closing window minimizes to Tray instead of quitting (prevents accidental/impulsive exit)
        FormClosing += (_, e) =>
        {
            if (!_allowExit)
            {
                e.Cancel = true;
                Hide();
                _trayIcon.ShowBalloonTip(2000, "Iron Shield läuft weiter", "Der Schutz bleibt im Hintergrund aktiv.", ToolTipIcon.Info);
            }
        };

        if (startMinimized)
        {
            WindowState = FormWindowState.Minimized;
            ShowInTaskbar = false;
            Load += (_, _) => Hide();
        }
    }

    private void ShowFromTray()
    {
        Show();
        ShowInTaskbar = true;
        WindowState = FormWindowState.Normal;
        Activate();
    }

    private void SwitchTab(int idx)
    {
        _activeTab = idx;
        for (int i = 0; i < _navButtons.Length; i++)
        {
            var selected = i == idx;
            _navButtons[i].BackColor = selected ? ShieldPalette.Crimson : ShieldPalette.Surface;
            _navButtons[i].ForeColor = selected ? Color.White : ShieldPalette.TextSecondary;
        }

        _contentHost.Controls.Clear();
        Control page = idx switch
        {
            0 => BuildDashboardPage(),
            1 => BuildAppsPage(),
            2 => BuildFilterPage(),
            _ => BuildHardcorePage()
        };
        page.Dock = DockStyle.Fill;
        _contentHost.Controls.Add(page);
        RefreshAllUi();
    }

    private Control BuildDashboardPage()
    {
        var panel = new Panel { AutoScroll = true };

        _adminBanner = new Panel
        {
            Location = new Point(0, 0),
            Size = new Size(600, 74),
            BackColor = Color.FromArgb(65, 245, 158, 11),
            Visible = false
        };
        _adminBannerLbl = new Label
        {
            ForeColor = ShieldPalette.Amber,
            Font = new Font("Segoe UI", 10F, FontStyle.Bold),
            Location = new Point(14, 10),
            Size = new Size(340, 54),
            TextAlign = ContentAlignment.MiddleLeft
        };
        var deactivateBtn = new Button
        {
            Text = "Schutz ausschalten",
            BackColor = ShieldPalette.Crimson,
            ForeColor = Color.White,
            FlatStyle = FlatStyle.Flat,
            Font = new Font("Segoe UI", 9.5F, FontStyle.Bold),
            Location = new Point(365, 18),
            Size = new Size(135, 38)
        };
        deactivateBtn.FlatAppearance.BorderSize = 0;
        deactivateBtn.Click += (_, _) => DisarmProtection();

        var relockBtn = new Button
        {
            Text = "Sperren",
            BackColor = ShieldPalette.SurfaceElevated,
            ForeColor = Color.White,
            FlatStyle = FlatStyle.Flat,
            Location = new Point(508, 18),
            Size = new Size(80, 38)
        };
        relockBtn.FlatAppearance.BorderSize = 0;
        relockBtn.Click += (_, _) =>
        {
            _state.RelockImmediately();
            RefreshAllUi();
        };
        _adminBanner.Controls.AddRange([_adminBannerLbl, deactivateBtn, relockBtn]);

        var hero = new Panel
        {
            Location = new Point(0, 86),
            Size = new Size(600, 270),
            BackColor = ShieldPalette.Surface
        };
        _heroStatusLabel = new Label
        {
            Font = new Font("Segoe UI", 18F, FontStyle.Bold),
            Location = new Point(20, 20),
            Size = new Size(560, 36),
            TextAlign = ContentAlignment.MiddleCenter
        };
        _heroSubLabel = new Label
        {
            ForeColor = ShieldPalette.TextSecondary,
            Font = new Font("Segoe UI", 10.5F),
            Location = new Point(20, 60),
            Size = new Size(560, 26),
            TextAlign = ContentAlignment.MiddleCenter
        };

        _statBlockedLbl = CreateStatBox(hero, "Blockiert", new Point(28, 106));
        _statAppsLbl = CreateStatBox(hero, "Gesperrte Apps", new Point(214, 106));
        _statHoldLbl = CreateStatBox(hero, "Haltezeit", new Point(400, 106));

        _primaryActionBtn = new Button
        {
            FlatStyle = FlatStyle.Flat,
            Font = new Font("Segoe UI", 12F, FontStyle.Bold),
            Location = new Point(40, 196),
            Size = new Size(520, 50),
            Cursor = Cursors.Hand
        };
        _primaryActionBtn.FlatAppearance.BorderSize = 0;
        _primaryActionBtn.Click += (_, _) =>
        {
            var cfg = _state.Snapshot();
            if (!cfg.IsProtectionActive)
            {
                ArmProtection();
            }
            else if (_state.IsHardcoreTimedLockActive)
            {
                MessageBox.Show(this,
                    $"Hardcore-Zeitsperre aktiv! Noch {ShieldPalette.FormatDurationHuman(_state.GetHardcoreRemainingMs())} gesperrt.",
                    "Iron Shield", MessageBoxButtons.OK, MessageBoxIcon.Warning);
            }
            else if (!_state.IsTemporarilyUnlocked)
            {
                PromptHoldToUnlock("Schutz ausschalten / Admin-Fenster öffnen");
            }
        };
        hero.Controls.AddRange([_heroStatusLabel, _heroSubLabel, _primaryActionBtn]);

        _tamperBadgeLbl = new Label
        {
            BackColor = ShieldPalette.Surface,
            ForeColor = ShieldPalette.Emerald,
            Font = new Font("Segoe UI", 10F, FontStyle.Bold),
            Location = new Point(0, 372),
            Size = new Size(600, 52),
            Padding = new Padding(14, 0, 14, 0),
            TextAlign = ContentAlignment.MiddleLeft
        };

        _lastBlockedLbl = new Label
        {
            BackColor = ShieldPalette.Surface,
            ForeColor = ShieldPalette.TextSecondary,
            Font = new Font("Segoe UI", 9.5F),
            Location = new Point(0, 436),
            Size = new Size(600, 44),
            Padding = new Padding(14, 0, 14, 0),
            TextAlign = ContentAlignment.MiddleLeft
        };

        var updatePanel = new Panel
        {
            BackColor = ShieldPalette.Surface,
            Location = new Point(0, 492),
            Size = new Size(600, 56)
        };
        _updateStatusLbl = new Label
        {
            Text = $"Auto-Update aktiv • Installierte Version: v{AutoUpdater.CurrentVersionString}",
            ForeColor = ShieldPalette.TextSecondary,
            Font = new Font("Segoe UI", 9.5F),
            Location = new Point(14, 0),
            Size = new Size(410, 56),
            TextAlign = ContentAlignment.MiddleLeft
        };
        _updateBtn = new Button
        {
            Text = "Update prüfen",
            BackColor = ShieldPalette.SurfaceElevated,
            ForeColor = ShieldPalette.TextPrimary,
            FlatStyle = FlatStyle.Flat,
            Font = new Font("Segoe UI", 9.5F, FontStyle.Bold),
            Location = new Point(436, 11),
            Size = new Size(150, 34),
            Cursor = Cursors.Hand
        };
        _updateBtn.FlatAppearance.BorderSize = 0;
        _updateBtn.Click += async (_, _) => await RunUpdateCheckAsync(silentIfUpToDate: false, autoInstall: true);
        updatePanel.Controls.AddRange([_updateStatusLbl, _updateBtn]);

        panel.Controls.AddRange([_adminBanner, hero, _tamperBadgeLbl, _lastBlockedLbl, updatePanel]);
        return panel;
    }

    private Label CreateStatBox(Panel parent, string caption, Point loc)
    {
        var box = new Panel
        {
            Location = loc,
            Size = new Size(172, 70),
            BackColor = ShieldPalette.Background
        };
        var valLbl = new Label
        {
            ForeColor = ShieldPalette.TextPrimary,
            Font = new Font("Segoe UI", 16F, FontStyle.Bold),
            Location = new Point(6, 8),
            Size = new Size(160, 32),
            TextAlign = ContentAlignment.MiddleCenter
        };
        var capLbl = new Label
        {
            Text = caption,
            ForeColor = ShieldPalette.TextMuted,
            Font = new Font("Segoe UI", 9F),
            Location = new Point(6, 42),
            Size = new Size(160, 20),
            TextAlign = ContentAlignment.MiddleCenter
        };
        box.Controls.AddRange([valLbl, capLbl]);
        parent.Controls.Add(box);
        return valLbl;
    }

    private Control BuildAppsPage()
    {
        var panel = new Panel();
        var title = new Label
        {
            Text = "Extra App-Blocker (Windows .exe)",
            Font = new Font("Segoe UI", 16F, FontStyle.Bold),
            Location = new Point(0, 0),
            Size = new Size(600, 32)
        };
        var sub = new Label
        {
            Text = "Gesperrte Programme werden sofort beendet. Hinzufügen geht sofort; Entfernen erfordert den 5-Minuten-Halteknopf.",
            ForeColor = ShieldPalette.TextSecondary,
            Font = new Font("Segoe UI", 9.5F),
            Location = new Point(0, 34),
            Size = new Size(600, 36)
        };

        _runningAppsCombo = new ComboBox
        {
            DropDownStyle = ComboBoxStyle.DropDownList,
            BackColor = ShieldPalette.Surface,
            ForeColor = ShieldPalette.TextPrimary,
            Location = new Point(0, 80),
            Size = new Size(430, 30)
        };
        LoadRunningProcessesIntoCombo();

        var addComboBtn = new Button
        {
            Text = "Auswahl sperren",
            BackColor = ShieldPalette.Crimson,
            ForeColor = Color.White,
            FlatStyle = FlatStyle.Flat,
            Location = new Point(440, 78),
            Size = new Size(160, 32)
        };
        addComboBtn.FlatAppearance.BorderSize = 0;
        addComboBtn.Click += (_, _) =>
        {
            if (_runningAppsCombo.SelectedItem is string proc && !string.IsNullOrWhiteSpace(proc))
            {
                _state.AddBlockedProcess(proc);
                RefreshAllUi();
            }
        };

        _appInput = new TextBox
        {
            PlaceholderText = "Oder Prozessname eingeben (z. B. steam, discord, telegram, tor)",
            BackColor = ShieldPalette.Surface,
            ForeColor = ShieldPalette.TextPrimary,
            Location = new Point(0, 122),
            Size = new Size(430, 30)
        };
        var addTxtBtn = new Button
        {
            Text = "Hinzufügen",
            BackColor = ShieldPalette.SurfaceElevated,
            ForeColor = Color.White,
            FlatStyle = FlatStyle.Flat,
            Location = new Point(440, 120),
            Size = new Size(160, 32)
        };
        addTxtBtn.FlatAppearance.BorderSize = 0;
        addTxtBtn.Click += (_, _) =>
        {
            if (!string.IsNullOrWhiteSpace(_appInput.Text))
            {
                _state.AddBlockedProcess(_appInput.Text);
                _appInput.Clear();
                RefreshAllUi();
            }
        };

        _blockedAppsList = new ListBox
        {
            BackColor = ShieldPalette.Surface,
            ForeColor = ShieldPalette.TextPrimary,
            BorderStyle = BorderStyle.FixedSingle,
            Font = new Font("Consolas", 11F),
            Location = new Point(0, 168),
            Size = new Size(600, 340)
        };

        var removeBtn = new Button
        {
            Text = "Ausgewählte App entsperren (bei aktivem Schutz 5 Min. halten)",
            BackColor = ShieldPalette.SurfaceElevated,
            ForeColor = ShieldPalette.Amber,
            FlatStyle = FlatStyle.Flat,
            Location = new Point(0, 520),
            Size = new Size(600, 42)
        };
        removeBtn.FlatAppearance.BorderSize = 0;
        removeBtn.Click += (_, _) =>
        {
            if (_blockedAppsList.SelectedItem is not string proc) return;
            if (!_state.RemoveBlockedProcess(proc))
            {
                PromptHoldToUnlock($"App-Sperre für {proc} aufheben", () =>
                {
                    _state.RemoveBlockedProcess(proc);
                    RefreshAllUi();
                });
            }
            else
            {
                RefreshAllUi();
            }
        };

        panel.Controls.AddRange([title, sub, _runningAppsCombo, addComboBtn, _appInput, addTxtBtn, _blockedAppsList, removeBtn]);
        return panel;
    }

    private void LoadRunningProcessesIntoCombo()
    {
        _runningAppsCombo.Items.Clear();
        var defaults = new[] { "steam", "discord", "telegram", "chrome", "msedge", "firefox", "brave", "opera", "tor" };
        var set = new SortedSet<string>(defaults, StringComparer.OrdinalIgnoreCase);
        try
        {
            foreach (var p in Process.GetProcesses())
            {
                if (!string.IsNullOrWhiteSpace(p.MainWindowTitle) &&
                    !string.Equals(p.ProcessName, "IronShield", StringComparison.OrdinalIgnoreCase))
                {
                    set.Add(p.ProcessName.ToLowerInvariant());
                }
                p.Dispose();
            }
        }
        catch { }
        foreach (var item in set) _runningAppsCombo.Items.Add(item);
        if (_runningAppsCombo.Items.Count > 0) _runningAppsCombo.SelectedIndex = 0;
    }

    private Control BuildFilterPage()
    {
        var panel = new Panel { AutoScroll = true };
        var title = new Label
        {
            Text = "18+ Filter & Schutzmodule",
            Font = new Font("Segoe UI", 16F, FontStyle.Bold),
            Location = new Point(0, 0),
            Size = new Size(600, 32)
        };
        var sub = new Label
        {
            Text = $"{BlocklistEngine.TotalBuiltInRuleCount}+ lokale Regeln + Windows Hosts-Sperre + 18+-Upstream-DNS.",
            ForeColor = ShieldPalette.TextSecondary,
            Font = new Font("Segoe UI", 9.5F),
            Location = new Point(0, 34),
            Size = new Size(600, 24)
        };

        _chkHostsDns = CreateToggleCheck("Systemweiter 18+-Hosts- & DNS-Filter (IPv4 + IPv6)", 66, val =>
        {
            if (!_state.SetHostsDnsFilterEnabled(val))
            {
                PromptHoldToUnlock("18+-DNS-Filter deaktivieren", () =>
                {
                    _state.SetHostsDnsFilterEnabled(false);
                    HostsAndDnsGuard.RemoveHostsBlock();
                    HostsAndDnsGuard.RestoreDhcpDns();
                    RefreshAllUi();
                });
            }
            else if (val && _state.Snapshot().IsProtectionActive)
            {
                var cfg = _state.Snapshot();
                Task.Run(() =>
                {
                    HostsAndDnsGuard.ApplyHostsBlock(cfg.CustomDomains, cfg.IsSafeSearchEnabled);
                    HostsAndDnsGuard.ApplyFamilyDns(cfg.DnsProvider, cfg.IsSafeSearchEnabled);
                });
            }
            else if (!val)
            {
                HostsAndDnsGuard.RemoveHostsBlock();
                HostsAndDnsGuard.RestoreDhcpDns();
            }
        });

        _chkSafeSearch = CreateToggleCheck("SafeSearch erzwingen (Google, Bing & DuckDuckGo – YT-Kommentare frei)", 96, val =>
        {
            if (!_state.SetSafeSearchEnabled(val))
            {
                PromptHoldToUnlock("SafeSearch deaktivieren", () =>
                {
                    _state.SetSafeSearchEnabled(false);
                    var cfg = _state.Snapshot();
                    if (cfg.IsProtectionActive && cfg.IsHostsDnsFilterEnabled)
                    {
                        Task.Run(() =>
                        {
                            HostsAndDnsGuard.ApplyHostsBlock(cfg.CustomDomains, false);
                            HostsAndDnsGuard.ApplyBrowserPolicies(false);
                        });
                    }
                    RefreshAllUi();
                });
            }
            else
            {
                var cfg = _state.Snapshot();
                if (cfg.IsProtectionActive && cfg.IsHostsDnsFilterEnabled)
                {
                    Task.Run(() =>
                    {
                        HostsAndDnsGuard.ApplyHostsBlock(cfg.CustomDomains, val);
                        HostsAndDnsGuard.ApplyBrowserPolicies(val);
                    });
                }
            }
        });

        _chkBrowser = CreateToggleCheck("Browser-Fenster & Suchbegriffs-Blocker (schließt Tab sofort)", 126, val =>
        {
            if (!_state.SetBrowserTitleFilterEnabled(val))
                PromptHoldToUnlock("Browser-Filter deaktivieren", () => { _state.SetBrowserTitleFilterEnabled(false); RefreshAllUi(); });
        });

        _chkIncognito = CreateToggleCheck("Inkognito- / InPrivate-Fenster blockieren", 156, val =>
        {
            if (!_state.SetBlockIncognitoEnabled(val))
                PromptHoldToUnlock("Inkognito-Blocker deaktivieren", () => { _state.SetBlockIncognitoEnabled(false); RefreshAllUi(); });
        });

        _chkTamper = CreateToggleCheck("Dauerhafter Deinstallations- & Manipulationsschutz (immer aktiv)", 186, val =>
        {
            if (!_state.SetTamperProtectionEnabled(val))
                PromptHoldToUnlock("Deinstallationsschutz deaktivieren", () => { _state.SetTamperProtectionEnabled(false); RefreshAllUi(); });
        });

        var dnsLbl = new Label
        {
            Text = "Upstream 18+-DNS-Server:",
            ForeColor = ShieldPalette.TextMuted,
            Font = new Font("Segoe UI", 9.5F, FontStyle.Bold),
            Location = new Point(0, 224),
            Size = new Size(240, 24)
        };
        _dnsCombo = new ComboBox
        {
            DropDownStyle = ComboBoxStyle.DropDownList,
            BackColor = ShieldPalette.Surface,
            ForeColor = ShieldPalette.TextPrimary,
            Location = new Point(250, 222),
            Size = new Size(350, 28)
        };
        _dnsCombo.Items.AddRange(["Cloudflare Family (1.1.1.3 + IPv6)", "CleanBrowsing Adult (185.228.168.168 + IPv6)", "AdGuard Family (94.140.14.15 + IPv6)"]);
        _dnsCombo.SelectedIndexChanged += (_, _) =>
        {
            if (_suppressCheckEvents) return;
            var opt = (DnsProviderOption)_dnsCombo.SelectedIndex;
            _state.SetDnsProvider(opt);
            var cfg = _state.Snapshot();
            if (cfg.IsProtectionActive && cfg.IsHostsDnsFilterEnabled)
                Task.Run(() => HostsAndDnsGuard.ApplyFamilyDns(opt, cfg.IsSafeSearchEnabled));
        };

        // Custom Domains
        _domainInput = new TextBox
        {
            PlaceholderText = "Eigene Domain sperren (z. B. beispiel.com)",
            BackColor = ShieldPalette.Surface,
            ForeColor = ShieldPalette.TextPrimary,
            Location = new Point(0, 266),
            Size = new Size(210, 28)
        };
        var addDomBtn = new Button
        {
            Text = "+",
            BackColor = ShieldPalette.Crimson,
            ForeColor = Color.White,
            FlatStyle = FlatStyle.Flat,
            Location = new Point(216, 265),
            Size = new Size(36, 28)
        };
        addDomBtn.FlatAppearance.BorderSize = 0;
        addDomBtn.Click += (_, _) =>
        {
            _state.AddCustomDomain(_domainInput.Text);
            _domainInput.Clear();
            RefreshAllUi();
        };
        var remDomBtn = new Button
        {
            Text = "-",
            BackColor = ShieldPalette.SurfaceElevated,
            ForeColor = ShieldPalette.Amber,
            FlatStyle = FlatStyle.Flat,
            Location = new Point(256, 265),
            Size = new Size(36, 28)
        };
        remDomBtn.FlatAppearance.BorderSize = 0;
        remDomBtn.Click += (_, _) =>
        {
            if (_customDomainsList.SelectedItem is not string d) return;
            if (!_state.RemoveCustomDomain(d))
                PromptHoldToUnlock($"Domain {d} entfernen", () => { _state.RemoveCustomDomain(d); RefreshAllUi(); });
            else RefreshAllUi();
        };
        _customDomainsList = new ListBox
        {
            BackColor = ShieldPalette.Surface,
            ForeColor = ShieldPalette.TextPrimary,
            Location = new Point(0, 302),
            Size = new Size(292, 230)
        };

        // Custom Keywords
        _keywordInput = new TextBox
        {
            PlaceholderText = "Eigenes Keyword (min. 3 Zeichen)",
            BackColor = ShieldPalette.Surface,
            ForeColor = ShieldPalette.TextPrimary,
            Location = new Point(308, 266),
            Size = new Size(210, 28)
        };
        var addKwBtn = new Button
        {
            Text = "+",
            BackColor = ShieldPalette.Crimson,
            ForeColor = Color.White,
            FlatStyle = FlatStyle.Flat,
            Location = new Point(524, 265),
            Size = new Size(36, 28)
        };
        addKwBtn.FlatAppearance.BorderSize = 0;
        addKwBtn.Click += (_, _) =>
        {
            _state.AddCustomKeyword(_keywordInput.Text);
            _keywordInput.Clear();
            RefreshAllUi();
        };
        var remKwBtn = new Button
        {
            Text = "-",
            BackColor = ShieldPalette.SurfaceElevated,
            ForeColor = ShieldPalette.Amber,
            FlatStyle = FlatStyle.Flat,
            Location = new Point(564, 265),
            Size = new Size(36, 28)
        };
        remKwBtn.FlatAppearance.BorderSize = 0;
        remKwBtn.Click += (_, _) =>
        {
            if (_customKeywordsList.SelectedItem is not string k) return;
            if (!_state.RemoveCustomKeyword(k))
                PromptHoldToUnlock($"Keyword {k} entfernen", () => { _state.RemoveCustomKeyword(k); RefreshAllUi(); });
            else RefreshAllUi();
        };
        _customKeywordsList = new ListBox
        {
            BackColor = ShieldPalette.Surface,
            ForeColor = ShieldPalette.TextPrimary,
            Location = new Point(308, 302),
            Size = new Size(292, 230)
        };

        panel.Controls.AddRange([
            title, sub, _chkHostsDns, _chkSafeSearch, _chkBrowser, _chkIncognito, _chkTamper,
            dnsLbl, _dnsCombo,
            _domainInput, addDomBtn, remDomBtn, _customDomainsList,
            _keywordInput, addKwBtn, remKwBtn, _customKeywordsList
        ]);
        return panel;
    }

    private CheckBox CreateToggleCheck(string text, int y, Action<bool> onChanged)
    {
        var chk = new CheckBox
        {
            Text = text,
            ForeColor = ShieldPalette.TextPrimary,
            Font = new Font("Segoe UI", 10F, FontStyle.Bold),
            Location = new Point(0, y),
            Size = new Size(600, 28)
        };
        chk.CheckedChanged += (_, _) =>
        {
            if (_suppressCheckEvents) return;
            onChanged(chk.Checked);
            RefreshAllUi();
        };
        return chk;
    }

    private Control BuildHardcorePage()
    {
        var panel = new Panel { AutoScroll = true };
        var title = new Label
        {
            Text = "Hardcore-Modus",
            Font = new Font("Segoe UI", 16F, FontStyle.Bold),
            Location = new Point(0, 0),
            Size = new Size(600, 32)
        };

        _hardcoreBannerLbl = new Label
        {
            BackColor = Color.FromArgb(70, 245, 158, 11),
            ForeColor = ShieldPalette.Amber,
            Font = new Font("Consolas", 13F, FontStyle.Bold),
            Location = new Point(0, 44),
            Size = new Size(600, 56),
            TextAlign = ContentAlignment.MiddleCenter,
            Visible = false
        };

        var holdLbl = new Label
        {
            Text = "Halteknopf-Dauer (Minimum fest bei 5 Minuten):",
            ForeColor = ShieldPalette.TextPrimary,
            Font = new Font("Segoe UI", 10.5F, FontStyle.Bold),
            Location = new Point(0, 114),
            Size = new Size(360, 28)
        };
        _holdMinutesCombo = new ComboBox
        {
            DropDownStyle = ComboBoxStyle.DropDownList,
            BackColor = ShieldPalette.Surface,
            ForeColor = ShieldPalette.TextPrimary,
            Location = new Point(370, 112),
            Size = new Size(230, 30)
        };
        _holdMinutesCombo.Items.AddRange(["5 Minuten (Minimum)", "10 Minuten", "15 Minuten", "20 Minuten", "30 Minuten"]);
        _holdMinutesCombo.SelectedIndexChanged += (_, _) =>
        {
            if (_suppressCheckEvents) return;
            int[] mins = [5, 10, 15, 20, 30];
            var selectedSec = mins[_holdMinutesCombo.SelectedIndex] * 60;
            if (!_state.SetHoldDurationSeconds(selectedSec))
            {
                PromptHoldToUnlock("Haltezeit verkürzen", () =>
                {
                    _state.SetHoldDurationSeconds(selectedSec);
                    RefreshAllUi();
                });
            }
            else
            {
                RefreshAllUi();
            }
        };

        var lockLbl = new Label
        {
            Text = "Zeitlich komplett unabschaltbare Sperre starten:",
            ForeColor = ShieldPalette.TextPrimary,
            Font = new Font("Segoe UI", 10.5F, FontStyle.Bold),
            Location = new Point(0, 166),
            Size = new Size(600, 26)
        };

        (string Label, long Ms)[] presets =
        [
            ("1 Stunde", 1L * 3_600_000L),
            ("6 Stunden", 6L * 3_600_000L),
            ("12 Stunden", 12L * 3_600_000L),
            ("24 Stunden", 24L * 3_600_000L),
            ("3 Tage", 72L * 3_600_000L),
            ("7 Tage", 168L * 3_600_000L)
        ];

        for (int i = 0; i < presets.Length; i++)
        {
            var preset = presets[i];
            var col = i % 2;
            var row = i / 2;
            var btn = new Button
            {
                Text = preset.Label,
                BackColor = ShieldPalette.Surface,
                ForeColor = ShieldPalette.Amber,
                FlatStyle = FlatStyle.Flat,
                Font = new Font("Segoe UI", 10.5F, FontStyle.Bold),
                Location = new Point(col * 306, 202 + row * 52),
                Size = new Size(294, 42),
                Cursor = Cursors.Hand
            };
            btn.FlatAppearance.BorderColor = ShieldPalette.Amber;
            btn.Click += (_, _) =>
            {
                var confirm = MessageBox.Show(this,
                    $"Iron Shield wird für {preset.Label} KOMPLETT unabschaltbar gesperrt.\n\nAuch der 5-Minuten-Halteknopf und die Uhrzeit-Einstellungen werden blockiert. Fortfahren?",
                    "Hardcore-Zeitsperre bestätigen",
                    MessageBoxButtons.YesNo, MessageBoxIcon.Warning);
                if (confirm == DialogResult.Yes)
                {
                    _state.StartHardcoreTimedLock(preset.Ms);
                    ArmProtection();
                }
            };
            panel.Controls.Add(btn);
        }

        _uninstallBtn = new Button
        {
            Text = "Iron Shield komplett beenden & Autostart entfernen (nur im Admin-Fenster)",
            BackColor = ShieldPalette.SurfaceElevated,
            ForeColor = ShieldPalette.TextSecondary,
            FlatStyle = FlatStyle.Flat,
            Font = new Font("Segoe UI", 9.5F, FontStyle.Bold),
            Location = new Point(0, 390),
            Size = new Size(600, 44)
        };
        _uninstallBtn.FlatAppearance.BorderSize = 0;
        _uninstallBtn.Click += (_, _) =>
        {
            if (!_state.IsTemporarilyUnlocked)
            {
                PromptHoldToUnlock("Deinstallationsschutz & Autostart entfernen", PerformFullExitAndUninstall);
            }
            else
            {
                PerformFullExitAndUninstall();
            }
        };

        panel.Controls.AddRange([title, _hardcoreBannerLbl, holdLbl, _holdMinutesCombo, lockLbl, _uninstallBtn]);
        return panel;
    }

    private void ArmProtection()
    {
        _state.ActivateProtection();
        AutostartAndWatchdog.EnsureInstalledAndAutostart();
        var cfg = _state.Snapshot();
        if (cfg.IsHostsDnsFilterEnabled)
        {
            Task.Run(() =>
            {
                HostsAndDnsGuard.ApplyHostsBlock(cfg.CustomDomains, cfg.IsSafeSearchEnabled);
                HostsAndDnsGuard.ApplyFamilyDns(cfg.DnsProvider, cfg.IsSafeSearchEnabled);
            });
        }
        RefreshAllUi();
    }

    private void DisarmProtection()
    {
        if (_state.DeactivateProtection())
        {
            Task.Run(() =>
            {
                HostsAndDnsGuard.RemoveHostsBlock();
                HostsAndDnsGuard.RestoreDhcpDns();
            });
            RefreshAllUi();
        }
    }

    private void PerformFullExitAndUninstall()
    {
        _state.SetTamperProtectionEnabled(false);
        _state.DeactivateProtection();
        AutostartAndWatchdog.UninstallProtectionAndAutostart();
        _guard.Stop();
        _allowExit = true;
        _trayIcon.Visible = false;
        Application.Exit();
    }

    private void PromptHoldToUnlock(string reason, Action? afterUnlock = null)
    {
        if (_state.IsHardcoreTimedLockActive)
        {
            MessageBox.Show(this,
                $"Hardcore-Zeitsperre aktiv! Noch {ShieldPalette.FormatDurationHuman(_state.GetHardcoreRemainingMs())} gesperrt.",
                "Iron Shield", MessageBoxButtons.OK, MessageBoxIcon.Warning);
            return;
        }

        var cfg = _state.Snapshot();
        using var dlg = new HoldToUnlockForm(cfg.HoldDurationSeconds, reason);
        if (dlg.ShowDialog(this) == DialogResult.OK && dlg.UnlockSucceeded)
        {
            if (_state.GrantTemporaryUnlockWindow())
            {
                afterUnlock?.Invoke();
                RefreshAllUi();
            }
        }
    }

    private void RefreshAllUi()
    {
        var cfg = _state.Snapshot();
        _suppressCheckEvents = true;

        if (_activeTab == 0)
        {
            RefreshDynamicLabels();
        }
        else if (_activeTab == 1)
        {
            _blockedAppsList.Items.Clear();
            foreach (var p in cfg.BlockedProcesses.OrderBy(x => x)) _blockedAppsList.Items.Add(p);
        }
        else if (_activeTab == 2)
        {
            _chkHostsDns.Checked = cfg.IsHostsDnsFilterEnabled;
            _chkSafeSearch.Checked = cfg.IsSafeSearchEnabled;
            _chkBrowser.Checked = cfg.IsBrowserTitleFilterEnabled;
            _chkIncognito.Checked = cfg.IsBlockIncognitoEnabled;
            _chkTamper.Checked = cfg.IsTamperProtectionEnabled;
            _dnsCombo.SelectedIndex = (int)cfg.DnsProvider;

            _customDomainsList.Items.Clear();
            foreach (var d in cfg.CustomDomains.OrderBy(x => x)) _customDomainsList.Items.Add(d);

            _customKeywordsList.Items.Clear();
            foreach (var k in cfg.CustomKeywords.OrderBy(x => x)) _customKeywordsList.Items.Add(k);
        }
        else if (_activeTab == 3)
        {
            int[] mins = [5, 10, 15, 20, 30];
            var idx = Array.IndexOf(mins, cfg.HoldDurationSeconds / 60);
            _holdMinutesCombo.SelectedIndex = idx >= 0 ? idx : 0;

            var hardcoreRem = _state.GetHardcoreRemainingMs();
            _hardcoreBannerLbl.Visible = cfg.IsProtectionActive && hardcoreRem > 0;
            if (_hardcoreBannerLbl.Visible)
                _hardcoreBannerLbl.Text = $"ZEITSPERRE LÄUFT: {ShieldPalette.FormatDurationHuman(hardcoreRem)}";
        }

        _suppressCheckEvents = false;
    }

    private void RefreshDynamicLabels()
    {
        if (_activeTab != 0) return;
        var cfg = _state.Snapshot();
        var unlocked = _state.IsTemporarilyUnlocked;
        var hardcoreRem = _state.GetHardcoreRemainingMs();

        _adminBanner.Visible = cfg.IsProtectionActive && unlocked;
        if (_adminBanner.Visible)
        {
            _adminBannerLbl.Text = $"ADMIN-FENSTER OFFEN – sperrt wieder in {ShieldPalette.FormatDurationHuman(_state.TemporaryUnlockRemainingMs)}";
        }

        if (cfg.IsProtectionActive && hardcoreRem > 0)
        {
            _heroStatusLabel.Text = "HARDCORE-SPERRE AKTIV";
            _heroStatusLabel.ForeColor = ShieldPalette.Amber;
            _heroSubLabel.Text = $"Unabschaltbar für noch {ShieldPalette.FormatDurationHuman(hardcoreRem)}";
            _primaryActionBtn.Text = $"GESPERRT ({ShieldPalette.FormatDurationHuman(hardcoreRem)})";
            _primaryActionBtn.BackColor = ShieldPalette.SurfaceElevated;
            _primaryActionBtn.ForeColor = ShieldPalette.Amber;
        }
        else if (cfg.IsProtectionActive)
        {
            _heroStatusLabel.Text = "IRON SHIELD 18+-SCHUTZ AKTIV";
            _heroStatusLabel.ForeColor = ShieldPalette.Emerald;
            _heroSubLabel.Text = $"Ausschalten nur nach {cfg.HoldDurationSeconds / 60} Min. Dauerhalten";
            _primaryActionBtn.Text = $"ENTSPERREN ({cfg.HoldDurationSeconds / 60} MIN. GEDRÜCKT HALTEN)";
            _primaryActionBtn.BackColor = ShieldPalette.SurfaceElevated;
            _primaryActionBtn.ForeColor = ShieldPalette.Crimson;
        }
        else
        {
            _heroStatusLabel.Text = "SCHUTZ INAKTIV";
            _heroStatusLabel.ForeColor = ShieldPalette.Crimson;
            _heroSubLabel.Text = "Aktiviere den Schutz für Hosts-, DNS-, Browser- & App-Sperre";
            _primaryActionBtn.Text = "SCHUTZ JETZT AKTIVIEREN";
            _primaryActionBtn.BackColor = ShieldPalette.Emerald;
            _primaryActionBtn.ForeColor = Color.Black;
        }

        _statBlockedLbl.Text = cfg.BlockedAttemptsTotal.ToString();
        _statAppsLbl.Text = cfg.BlockedProcesses.Count.ToString();
        _statHoldLbl.Text = $"{cfg.HoldDurationSeconds / 60} Min";

        _tamperBadgeLbl.Text = cfg.IsTamperProtectionEnabled
            ? "✓ Allgemeiner Deinstallations-, Autostart- & Task-Manager-Schutz: AKTIV"
            : "⚠ Deinstallationsschutz deaktiviert (im Admin-Fenster)";
        _tamperBadgeLbl.ForeColor = cfg.IsTamperProtectionEnabled ? ShieldPalette.Emerald : ShieldPalette.Amber;

        _lastBlockedLbl.Text = string.IsNullOrEmpty(cfg.LastBlockedItem)
            ? "Noch keine Blockierungen protokolliert."
            : $"Zuletzt blockiert: {cfg.LastBlockedItem}";
    }

    private void StartAutoUpdateLoop()
    {
        Task.Run(async () =>
        {
            await Task.Delay(TimeSpan.FromSeconds(10)).ConfigureAwait(false);
            while (!IsDisposed)
            {
                try
                {
                    await RunUpdateCheckAsync(silentIfUpToDate: true, autoInstall: true).ConfigureAwait(false);
                }
                catch { }
                await Task.Delay(TimeSpan.FromHours(6)).ConfigureAwait(false);
            }
        });
    }

    private async Task RunUpdateCheckAsync(bool silentIfUpToDate, bool autoInstall)
    {
        if (_updateInProgress) return;
        _updateInProgress = true;

        void SetStatus(string text, Color? color = null, bool enableBtn = true)
        {
            if (IsDisposed || !IsHandleCreated) return;
            BeginInvoke(() =>
            {
                if (_activeTab == 0 && _updateStatusLbl != null && !_updateStatusLbl.IsDisposed)
                {
                    _updateStatusLbl.Text = text;
                    _updateStatusLbl.ForeColor = color ?? ShieldPalette.TextSecondary;
                    _updateBtn.Enabled = enableBtn;
                }
            });
        }

        try
        {
            if (!silentIfUpToDate) SetStatus("Suche nach Updates...", ShieldPalette.TextSecondary, enableBtn: false);

            var check = await AutoUpdater.CheckForUpdateAsync().ConfigureAwait(false);
            if (!check.Success)
            {
                if (!silentIfUpToDate) SetStatus(check.Message, ShieldPalette.Amber, enableBtn: true);
                return;
            }

            if (!check.UpdateAvailable)
            {
                SetStatus($"Aktuell: v{check.CurrentVersion} (Auto-Update aktiv)", ShieldPalette.Emerald, enableBtn: true);
                return;
            }

            SetStatus($"Lade Update v{check.LatestVersion} herunter... 0%", ShieldPalette.Amber, enableBtn: false);

            var progress = new Progress<int>(pct =>
            {
                SetStatus($"Lade Update v{check.LatestVersion} herunter... {pct}%", ShieldPalette.Amber, enableBtn: false);
            });

            var downloadedExe = await AutoUpdater.DownloadUpdateAsync(check.DownloadUrl, progress).ConfigureAwait(false);
            SetStatus($"Installiere v{check.LatestVersion} & starte neu...", ShieldPalette.Emerald, enableBtn: false);

            if (autoInstall)
            {
                var startMin = !Visible || WindowState == FormWindowState.Minimized;
                _allowExit = true;
                AutoUpdater.LaunchUpdateSwap(downloadedExe, startMin);
                if (!IsDisposed && IsHandleCreated)
                    BeginInvoke(Application.Exit);
            }
        }
        catch (Exception ex)
        {
            SetStatus($"Update-Fehler: {ex.Message}", ShieldPalette.Crimson, enableBtn: true);
        }
        finally
        {
            _updateInProgress = false;
        }
    }
}

