# Firewall Configuration (mDNS & Static TCP Transfer)

Because you control the TCP port in your mDNS SRV record (or via config in clients like `rquickshare` / kiraDrop), you only need **two inbound rules** on your host machine: **UDP 5353** (mDNS discovery) and your chosen **TCP transfer port** (e.g. `47130` for Quick Share / custom binaries, or `53317` for kiraDrop / LocalSend v2).

---

## Linux (`ufw` — Ubuntu / Debian)

```bash
sudo ufw allow 5353/udp comment "Quick Share mDNS"
sudo ufw allow 47130/tcp comment "Quick Share Transfer"
sudo ufw allow 53317/tcp comment "kiraDrop Transfer"
```

## Linux (`firewalld` — Fedora / RHEL)

```bash
sudo firewall-cmd --permanent --add-service=mdns
sudo firewall-cmd --permanent --add-port=47130/tcp
sudo firewall-cmd --permanent --add-port=53317/tcp
sudo firewall-cmd --reload
```

## Windows (PowerShell as Administrator)

If running the official **Google Quick Share** Windows app (which uses dynamic ports), allow the executable directly:

```powershell
New-NetFirewallRule -DisplayName "Google Quick Share" -Direction Inbound -Program "C:\Program Files\Google\Quick Share\quickshare.exe" -Action Allow -Profile Private,Public
```

If running your own custom binary on static port `47130` (plus kiraDrop `53317`):

```powershell
New-NetFirewallRule -DisplayName "Custom Quick Share mDNS" -Direction Inbound -Protocol UDP -LocalPort 5353 -Action Allow
New-NetFirewallRule -DisplayName "Custom Quick Share TCP" -Direction Inbound -Protocol TCP -LocalPort 47130 -Action Allow
New-NetFirewallRule -DisplayName "kiraDrop TCP" -Direction Inbound -Protocol TCP -LocalPort 53317 -Action Allow
```

## macOS

When prompted by macOS Application Firewall on first launch, allow incoming connections for `kiraDrop`. You can verify under **System Settings → Network → Firewall → Options**.
