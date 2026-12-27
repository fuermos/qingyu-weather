using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Text;
using System.Threading;
using System.Web.Script.Serialization;

namespace QingyuWeatherDesktop
{
    /// <summary>
    /// 局域网计步接收：手机 App（或支持 HTTP 推送的桥接工具/手表端）POST /steps，
    /// 组件在桌面显示今日步数。仅监听局域网端口，不依赖云服务。
    /// </summary>
    public partial class WidgetForm
    {
        private TcpListener stepListener = null;
        private volatile bool stepListenerRunning = false;
        private Thread stepListenerThread = null;
        private readonly object stepSyncSync = new object();

        private void StartStepListener()
        {
            if (stepListenerRunning) return;
            int port = config.stepPort;
            if (port < 1024 || port > 65535)
            {
                port = 8765;
                config.stepPort = port;
            }
            try
            {
                stepListener = new TcpListener(IPAddress.Any, port);
                stepListener.Start();
                stepListenerRunning = true;
                stepListenerThread = new Thread(StepListenerLoop);
                stepListenerThread.IsBackground = true;
                stepListenerThread.Name = "QingyuStepSync";
                stepListenerThread.Start();
                RuntimeLog.Info("计步", "已启动局域网计步接收：http://" + GetLanIpv4() + ":" + port + "/steps");
            }
            catch (Exception ex)
            {
                stepListenerRunning = false;
                try { if (stepListener != null) stepListener.Stop(); } catch { }
                stepListener = null;
                RuntimeLog.Warn("计步", "启动计步接收端口 " + port + " 失败（可能被占用）", ex);
            }
        }

        private void StopStepListener()
        {
            stepListenerRunning = false;
            try { if (stepListener != null) stepListener.Stop(); } catch { }
            stepListener = null;
        }

        private void StepListenerLoop()
        {
            while (stepListenerRunning)
            {
                try
                {
                    TcpClient client = stepListener.AcceptTcpClient();
                    ThreadPool.QueueUserWorkItem(delegate(object state)
                    {
                        HandleStepClient((TcpClient)state);
                    }, client);
                }
                catch (SocketException)
                {
                    if (!stepListenerRunning) break;
                }
                catch (ObjectDisposedException)
                {
                    break;
                }
                catch (Exception ex)
                {
                    RuntimeLog.Warn("计步", "接收计步推送连接失败", ex);
                }
            }
        }

        private void HandleStepClient(TcpClient client)
        {
            try
            {
                client.ReceiveTimeout = 4000;
                client.SendTimeout = 4000;
                using (NetworkStream stream = client.GetStream())
                {
                    string requestText = ReadHttpRequest(stream);
                    if (requestText == null)
                    {
                        WriteHttpResponse(stream, 400, "Bad Request", "{\"ok\":false,\"error\":\"bad request\"}");
                        return;
                    }
                    int headerEnd = requestText.IndexOf("\r\n\r\n", StringComparison.Ordinal);
                    string headerText = headerEnd >= 0 ? requestText.Substring(0, headerEnd) : requestText;
                    string body = headerEnd >= 0 ? requestText.Substring(headerEnd + 4) : "";
                    string[] lines = headerText.Split(new string[] { "\r\n" }, StringSplitOptions.None);
                    if (lines.Length == 0) return;
                    string[] first = lines[0].Split(' ');
                    if (first.Length < 2)
                    {
                        WriteHttpResponse(stream, 400, "Bad Request", "{\"ok\":false,\"error\":\"bad request\"}");
                        return;
                    }
                    string method = first[0].ToUpperInvariant();
                    string fullTarget = first[1];
                    string path = fullTarget.Split('?')[0];
                    string query = fullTarget.IndexOf('?') >= 0 ? fullTarget.Substring(fullTarget.IndexOf('?') + 1) : "";
                    if (path != "/steps" && path != "/steps/")
                    {
                        WriteHttpResponse(stream, 404, "Not Found", "{\"ok\":false,\"error\":\"not found\"}");
                        return;
                    }
                    if (method == "GET")
                    {
                        WriteHttpResponse(stream, 200, "OK", BuildStepStateJson());
                        return;
                    }
                    if (method != "POST")
                    {
                        WriteHttpResponse(stream, 405, "Method Not Allowed", "{\"ok\":false,\"error\":\"method not allowed\"}");
                        return;
                    }

                    long steps;
                    string date;
                    string source;
                    string error;
                    if (!ParseStepPayload(body, query, out steps, out date, out source, out error))
                    {
                        JavaScriptSerializer errJson = new JavaScriptSerializer();
                        WriteHttpResponse(stream, 400, "Bad Request",
                            errJson.Serialize(new Dictionary<string, object>
                            {
                                { "ok", false },
                                { "error", error }
                            }));
                        return;
                    }

                    long updatedAt = UnixMs();
                    Action applyPush = delegate
                    {
                        lock (stepSyncSync)
                        {
                            config.stepCount = steps;
                            config.stepDate = date;
                            config.stepSource = source;
                            config.stepUpdatedAt = updatedAt;
                            SaveConfig();
                        }
                        RuntimeLog.Info("计步", "收到步数推送：" + steps + " 步，日期=" + date + "，来源=" + source);
                        UpdateLayered();
                    };
                    try
                    {
                        if (IsDisposed || !IsHandleCreated)
                            throw new ObjectDisposedException("WidgetForm");
                        if (InvokeRequired) Invoke(applyPush);
                        else applyPush();
                    }
                    catch (Exception applyEx)
                    {
                        RuntimeLog.Warn("计步", "应用步数推送失败", applyEx);
                        WriteHttpResponse(stream, 503, "Service Unavailable", "{\"ok\":false,\"error\":\"widget not ready\"}");
                        return;
                    }

                    JavaScriptSerializer json = new JavaScriptSerializer();
                    WriteHttpResponse(stream, 200, "OK", json.Serialize(new Dictionary<string, object>
                    {
                        { "ok", true },
                        { "steps", steps },
                        { "date", date },
                        { "source", source },
                        { "updatedAt", updatedAt }
                    }));
                }
            }
            catch (Exception ex)
            {
                RuntimeLog.Warn("计步", "处理计步推送请求失败", ex);
            }
            finally
            {
                try { client.Close(); } catch { }
            }
        }

        private static string ReadHttpRequest(NetworkStream stream)
        {
            MemoryStream ms = new MemoryStream();
            byte[] buffer = new byte[2048];
            int headerEnd = -1;
            while (headerEnd < 0)
            {
                int n = stream.Read(buffer, 0, buffer.Length);
                if (n <= 0) break;
                ms.Write(buffer, 0, n);
                if (ms.Length > 65536) return null;
                byte[] current = ms.ToArray();
                headerEnd = FindHeaderEnd(current);
            }
            if (headerEnd < 0) return null;
            byte[] snapshot = ms.ToArray();
            string headerText = Encoding.ASCII.GetString(snapshot, 0, headerEnd);
            int contentLength = 0;
            string[] headerLines = headerText.Split(new string[] { "\r\n" }, StringSplitOptions.None);
            for (int i = 1; i < headerLines.Length; i++)
            {
                int colon = headerLines[i].IndexOf(':');
                if (colon <= 0) continue;
                string name = headerLines[i].Substring(0, colon).Trim();
                if (string.Equals(name, "Content-Length", StringComparison.OrdinalIgnoreCase))
                {
                    int.TryParse(headerLines[i].Substring(colon + 1).Trim(), out contentLength);
                }
            }
            if (contentLength < 0 || contentLength > 16384) return null;
            int bodyHave = snapshot.Length - (headerEnd + 4);
            while (bodyHave < contentLength)
            {
                int n = stream.Read(buffer, 0, buffer.Length);
                if (n <= 0) break;
                ms.Write(buffer, 0, n);
                bodyHave += n;
                if (ms.Length > 65536) return null;
            }
            byte[] all = ms.ToArray();
            int bodyLen = Math.Min(contentLength, Math.Max(0, all.Length - (headerEnd + 4)));
            return Encoding.UTF8.GetString(all, 0, headerEnd + 4 + bodyLen);
        }

        private static int FindHeaderEnd(byte[] data)
        {
            for (int i = 0; i <= data.Length - 4; i++)
            {
                if (data[i] == 13 && data[i + 1] == 10 && data[i + 2] == 13 && data[i + 3] == 10)
                    return i;
            }
            return -1;
        }

        private static void WriteHttpResponse(NetworkStream stream, int status, string reason, string jsonBody)
        {
            byte[] body = Encoding.UTF8.GetBytes(jsonBody ?? "{}");
            string header = "HTTP/1.1 " + status + " " + reason + "\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: " + body.Length + "\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Access-Control-Allow-Headers: Content-Type\r\n" +
                "Connection: close\r\n\r\n";
            byte[] head = Encoding.ASCII.GetBytes(header);
            stream.Write(head, 0, head.Length);
            stream.Write(body, 0, body.Length);
            stream.Flush();
        }

        private bool ParseStepPayload(string body, string query, out long steps, out string date, out string source, out string error)
        {
            steps = 0;
            date = "";
            source = "";
            error = "缺少 steps 字段";
            Dictionary<string, object> data = new Dictionary<string, object>();
            string trimmed = (body ?? "").Trim();
            if (trimmed.Length > 0 && trimmed.StartsWith("{"))
            {
                try
                {
                    JavaScriptSerializer json = new JavaScriptSerializer();
                    data = json.Deserialize<Dictionary<string, object>>(trimmed) ?? new Dictionary<string, object>();
                }
                catch
                {
                    error = "JSON 格式无效";
                    return false;
                }
            }
            else if (trimmed.Length > 0 || !string.IsNullOrEmpty(query))
            {
                string raw = !string.IsNullOrEmpty(query) ? query : trimmed;
                if (!string.IsNullOrEmpty(query) && trimmed.Length > 0)
                    raw = query + "&" + trimmed;
                foreach (string pair in raw.Split('&'))
                {
                    int eq = pair.IndexOf('=');
                    if (eq <= 0) continue;
                    string k = Uri.UnescapeDataString(pair.Substring(0, eq).Replace('+', ' '));
                    string v = Uri.UnescapeDataString(pair.Substring(eq + 1).Replace('+', ' '));
                    data[k] = v;
                }
            }

            object rawSteps;
            if (!data.TryGetValue("steps", out rawSteps))
            {
                error = "缺少 steps 字段";
                return false;
            }
            if (!TryReadLong(rawSteps, out steps))
            {
                error = "steps 必须是非负整数";
                return false;
            }
            if (steps < 0 || steps > 200000)
            {
                error = "steps 超出范围（0–200000）";
                return false;
            }

            object rawDate;
            if (data.TryGetValue("date", out rawDate) && rawDate != null)
                date = rawDate.ToString().Trim();
            DateTime parsedDate;
            if (string.IsNullOrEmpty(date))
                date = DateTime.Now.ToString("yyyy-MM-dd", CultureInfo.InvariantCulture);
            else if (!DateTime.TryParseExact(date, "yyyy-MM-dd", CultureInfo.InvariantCulture,
                DateTimeStyles.None, out parsedDate))
            {
                error = "date 格式应为 yyyy-MM-dd";
                return false;
            }

            object rawSource;
            if (data.TryGetValue("source", out rawSource) && rawSource != null)
                source = rawSource.ToString().Trim();
            source = NormalizeStepSource(source);
            error = "";
            return true;
        }

        private static bool TryReadLong(object value, out long result)
        {
            result = 0;
            if (value == null) return false;
            if (value is int) { result = (int)value; return true; }
            if (value is long) { result = (long)value; return true; }
            if (value is decimal) { result = (long)(decimal)value; return true; }
            if (value is double)
            {
                double d = (double)value;
                if (double.IsNaN(d) || double.IsInfinity(d)) return false;
                result = (long)d;
                return true;
            }
            return long.TryParse(value.ToString().Trim(), NumberStyles.Integer, CultureInfo.InvariantCulture, out result);
        }

        private static string NormalizeStepSource(string raw)
        {
            string text = (raw ?? "").Trim();
            if (text.Length == 0) return "phone";
            string lower = text.ToLowerInvariant();
            if (lower == "phone" || lower == "手机") return "phone";
            if (lower == "watch" || lower == "手表") return "watch";
            char[] chars = text.ToCharArray();
            string cleaned = "";
            for (int i = 0; i < chars.Length && cleaned.Length < 12; i++)
            {
                char c = chars[i];
                if (char.IsLetterOrDigit(c) || c == '_' || c == '-') cleaned += c;
            }
            return cleaned.Length > 0 ? cleaned : "other";
        }

        private static string StepSourceLabel(string source)
        {
            string s = NormalizeStepSource(source);
            if (s == "phone") return Loc.T("手机");
            if (s == "watch") return Loc.T("手表");
            return Loc.T("其他");
        }

        private static long UnixMs()
        {
            return (long)(DateTime.UtcNow - new DateTime(1970, 1, 1, 0, 0, 0, DateTimeKind.Utc)).TotalMilliseconds;
        }

        private bool HasTodaySteps()
        {
            return config.stepCount >= 0 &&
                config.stepDate == DateTime.Now.ToString("yyyy-MM-dd", CultureInfo.InvariantCulture);
        }

        private string StepFooterText()
        {
            if (!HasTodaySteps()) return "";
            if (Loc.IsEnglish) return "Steps " + config.stepCount;
            return "今日 " + config.stepCount + " 步";
        }

        private string StepDetailLine()
        {
            if (config.stepCount < 0)
                return Loc.T("今日步数 未同步 · 等待手机/手表推送");
            if (!HasTodaySteps())
            {
                if (Loc.IsEnglish)
                    return "Steps today: not synced · last " + config.stepDate + " " + config.stepCount;
                return "今日步数 未同步 · 上次 " + config.stepDate + " " + config.stepCount + " 步";
            }
            string time = config.stepUpdatedAt > 0
                ? DateTimeOffset.FromUnixTimeMilliseconds(config.stepUpdatedAt).ToLocalTime().ToString("HH:mm", CultureInfo.InvariantCulture)
                : "--:--";
            if (Loc.IsEnglish)
                return "Steps today " + config.stepCount + " · " + StepSourceLabel(config.stepSource) + " · " + time;
            return "今日步数 " + config.stepCount + " 步 · " + StepSourceLabel(config.stepSource) + " · " + time;
        }

        private string StepPushUrl()
        {
            return "http://" + GetLanIpv4() + ":" + config.stepPort + "/steps";
        }

        private string BuildStepStateJson()
        {
            long steps;
            string date;
            string source;
            long updatedAt;
            lock (stepSyncSync)
            {
                steps = config.stepCount;
                date = config.stepDate ?? "";
                source = config.stepSource ?? "";
                updatedAt = config.stepUpdatedAt;
            }
            JavaScriptSerializer json = new JavaScriptSerializer();
            return json.Serialize(new Dictionary<string, object>
            {
                { "ok", true },
                { "steps", steps },
                { "date", date },
                { "source", source },
                { "updatedAt", updatedAt },
                { "serverTime", UnixMs() }
            });
        }

        private static string GetLanIpv4()
        {
            string fallback = "";
            try
            {
                NetworkInterface[] nics = NetworkInterface.GetAllNetworkInterfaces();
                foreach (NetworkInterface nic in nics)
                {
                    if (nic.OperationalStatus != OperationalStatus.Up) continue;
                    if (nic.NetworkInterfaceType == NetworkInterfaceType.Loopback ||
                        nic.NetworkInterfaceType == NetworkInterfaceType.Tunnel) continue;
                    string label = ((nic.Name ?? "") + " " + (nic.Description ?? "")).ToLowerInvariant();
                    bool virtualAdapter = label.Contains("vpn") || label.Contains("zerotier") ||
                        label.Contains("tailscale") || label.Contains("wireguard") ||
                        label.Contains("wsl") || label.Contains("docker") ||
                        label.Contains("vmware") || label.Contains("virtualbox") ||
                        label.Contains("hyper-v") || label.Contains("virtual");
                    bool hasGateway = false;
                    try
                    {
                        foreach (GatewayIPAddressInformation gateway in nic.GetIPProperties().GatewayAddresses)
                        {
                            if (gateway.Address != null &&
                                gateway.Address.AddressFamily == AddressFamily.InterNetwork)
                            {
                                hasGateway = true;
                                break;
                            }
                        }
                    }
                    catch { }
                    bool lanType = nic.NetworkInterfaceType == NetworkInterfaceType.Ethernet ||
                        nic.NetworkInterfaceType == NetworkInterfaceType.Wireless80211;
                    foreach (UnicastIPAddressInformation addr in nic.GetIPProperties().UnicastAddresses)
                    {
                        IPAddress ip = addr.Address;
                        if (ip == null || ip.AddressFamily != AddressFamily.InterNetwork) continue;
                        string text = ip.ToString();
                        if (IPAddress.IsLoopback(ip) || text.StartsWith("169.254.")) continue;
                        bool isPrivateLan = text.StartsWith("192.168.") || text.StartsWith("10.") ||
                            IsPrivate172(text);
                        if (virtualAdapter) continue;
                        if (hasGateway && lanType && isPrivateLan) return text;
                        if (hasGateway && isPrivateLan && fallback.Length == 0) fallback = text;
                        if (lanType && isPrivateLan && fallback.Length == 0) fallback = text;
                        if (fallback.Length == 0 && isPrivateLan && text.StartsWith("192.168.")) fallback = text;
                    }
                }
            }
            catch { }
            if (fallback.Length > 0) return fallback;
            try
            {
                IPHostEntry host = Dns.GetHostEntry(Dns.GetHostName());
                for (int i = 0; i < host.AddressList.Length; i++)
                {
                    IPAddress ip = host.AddressList[i];
                    if (ip.AddressFamily == AddressFamily.InterNetwork && !IPAddress.IsLoopback(ip))
                    {
                        string text = ip.ToString();
                        if (!text.StartsWith("169.254.")) return text;
                    }
                }
            }
            catch { }
            return "127.0.0.1";
        }

        private static bool IsPrivate172(string text)
        {
            string[] parts = text.Split('.');
            if (parts.Length != 4) return false;
            int second;
            if (!int.TryParse(parts[1], out second)) return false;
            return second >= 16 && second <= 31;
        }
    }
}