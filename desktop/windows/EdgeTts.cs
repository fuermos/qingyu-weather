using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Net;
using System.Net.Security;
using System.Net.Sockets;
using System.Security.Authentication;
using System.Security.Cryptography;
using System.Text;
using System.Threading;

namespace QingyuWeatherDesktop
{
    /// <summary>
    /// Edge TTS Sec-MS-GEC v2 token 计算（移植自 Android 端 EdgeGec.kt，原始算法来自 MIT 许可的 tts-edge-java）。
    /// 在线接口可能随时变更；失败时由调用方回退到系统 TTS。
    /// </summary>
    public static class EdgeGec
    {
        private const string TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4";

        private static int H(string s) { return unchecked((int)Convert.ToUInt32(s, 16)); }
        private static int U(int x, int n) { return (int)((uint)x >> n); }
        private static int Ror(int x, int n) { return (int)(((uint)x >> n) | ((uint)x << (32 - n))); }
        private static int Swap(int x) { return Ror(x, 16); }
        private static int S0(int x) { return Ror(x, 7) ^ Ror(x, 18) ^ U(x, 3); }
        private static int S1(int x) { return Ror(x, 17) ^ Ror(x, 19) ^ U(x, 10); }

        private static readonly int[] INITIAL = { H("6A09E667"), H("BB67AE85"), H("3C6EF372"), H("A54FF53A"), H("510E527F"), H("9B05688C"), H("1F83D9AB"), H("5BE0CD19") };
        private static readonly int[] RESUME_STATE = { H("FD9FBEA2"), H("91243CE7"), H("BE499094"), H("CD2E1E0A"), H("6C006F49"), H("04BD35AB"), H("FEB0A7E4"), H("03EFFBD2") };
        private static readonly int[] SCHEDULE = { H("EB24BF9E"), H("1558691F"), H("A0C09EE2"), H("0CFA32BA"), H("A622EE8C"), H("D1DD9491"), H("C0DD25A0"), H("F9E70AB6"), H("F0C31573"), H("7058CE4E"), H("7188E606"), H("00E5AB33"), H("D258B060"), H("72766564") };
        private static readonly int[] ROUNDS = {
            H("428A2F98"), H("71374491"), H("B5C0FBCF"), H("E9B5DBA5"), H("3956C25B"), H("59F111F1"), H("923F82A4"), H("AB1C5ED5"),
            H("D807AA98"), H("12835B01"), H("243185BE"), H("550C7DC3"), H("72BE5D74"), H("80DEB1FE"), H("9BDC06A7"), H("C19BF174"),
            H("E49B69C1"), H("EFBE4786"), H("0FC19DC6"), H("240CA1CC"), H("2DE92C6F"), H("4A7484AA"), H("5CB0A9DC"), H("76F988DA"),
            H("983E5152"), H("A831C66D"), H("B00327C8"), H("BF597FC7"), H("C6E00BF3"), H("D5A79147"), H("06CA6351"), H("14292967"),
            H("27B70A85"), H("2E1B2138"), H("4D2C6DFC"), H("53380D13"), H("650A7354"), H("766A0ABB"), H("81C2C92E"), H("92722C85"),
            H("A2BFE8A1"), H("A81A664B"), H("C24B8B70"), H("C76C51A3"), H("D192E819"), H("D6990624"), H("F40E3585"), H("106AA070"),
            H("19A4C116"), H("1E376C08"), H("2748774C"), H("34B0BCB5"), H("391C0CB3"), H("4ED8AA4A"), H("5B9CCA4F"), H("682E6FF3"),
            H("748F82EE"), H("78A5636F"), H("84C87814"), H("8CC70208"), H("90BEFFFA"), H("A4506CEB"), H("BEF9A3F7"), H("C67178F2")
        };
        private static readonly int[][] COEFFICIENTS = {
            new[] { H("E82E91B1"), H("B32700D0") }, new[] { H("44DE24C6"), H("88DFF51D") },
            new[] { H("3BEB65BC"), H("29514038") }, new[] { H("C89C5933"), H("B328CBDF") },
            new[] { H("8D1EC211"), H("D405B4D5") }, new[] { H("314EF5D5"), H("26E55F3C") },
            new[] { H("E92491B1"), H("607801C6") }, new[] { H("F0A5B9D5"), H("82B2C1FB") },
            new[] { H("06064CF3"), H("FA51A3DA") }, new[] { H("DA79FA60"), H("207CC464") },
            new[] { H("BED20560"), H("3C3C74F3") }, new[] { H("89F9C9F8"), H("D2D14B61") },
            new[] { H("35FA38C6"), H("BB04A2C1") }, new[] { H("CB49E3C6"), H("C5626167") }
        };

        private static int ReadBE(byte[] p, int off) { return unchecked((p[off] << 24) | (p[off + 1] << 16) | (p[off + 2] << 8) | p[off + 3]); }
        private static int ReadLE(byte[] p, int off) { return unchecked((p[off + 3] << 24) | (p[off + 2] << 16) | (p[off + 1] << 8) | p[off]); }

        private static void Expand(int[] w, int first)
        {
            for (int i = first; i < 64; i++)
                w[i] = unchecked(S1(w[i - 2]) + w[i - 7] + S0(w[i - 15]) + w[i - 16]);
        }

        private static void Compress(int[] state, int[] w, int first)
        {
            int a = state[0], b = state[1], c = state[2], d = state[3], e = state[4], f = state[5], g = state[6], h = state[7];
            for (int i = first; i < 64; i++)
            {
                int k = (first == 14 && i == 14) ? H("C9DC06A7") : ROUNDS[i];
                int t1 = unchecked(h + (Ror(e, 6) ^ Ror(e, 11) ^ Ror(e, 25)) + (g ^ (e & (f ^ g))) + k + w[i]);
                int t2 = unchecked((Ror(a, 2) ^ Ror(a, 13) ^ Ror(a, 22)) + ((a & b) | (c & (a | b))));
                h = g; g = f; f = e; e = unchecked(d + t1); d = c; c = b; b = a; a = unchecked(t1 + t2);
            }
            int[] work = { a, b, c, d, e, f, g, h };
            for (int i = 0; i < 8; i++)
                state[i] = unchecked((first == 14 ? INITIAL[i] : state[i]) + work[i]);
        }

        public static string GenerateToken(long fileTimeTicks)
        {
            long time = fileTimeTicks - (fileTimeTicks % 3000000000L);
            string dataStr = time.ToString(CultureInfo.InvariantCulture) + TOKEN;
            byte[] bytes = Encoding.ASCII.GetBytes(dataStr);
            int len = bytes.Length;
            int[] w = new int[64];
            w[14] = ((bytes[0] & 0xFF) << 16) | ((bytes[1] & 0xFF) << 8) | (bytes[2] & 0xFF);
            w[15] = ReadBE(bytes, 3);
            for (int i = 16; i < 30; i++)
            {
                int v = SCHEDULE[i - 16];
                if (i - 2 >= 14) v = unchecked(v + (S1(w[i - 2]) ^ (i == 16 ? 0x000B92C0 : 0)));
                if (i - 7 >= 14) v = unchecked(v + w[i - 7]);
                if (i - 15 >= 14) v = unchecked(v + (S0(w[i - 15]) ^ (i == 29 ? 0x059C0B80 : 0)));
                w[i] = v;
            }
            w[30] = unchecked(S1(w[28]) + w[23] + S0(w[15]) + w[14] + H("C9DC06A7") - ROUNDS[14]);
            Expand(w, 31);
            int[] state = (int[])RESUME_STATE.Clone();
            Compress(state, w, 14);

            byte[] padded = new byte[128];
            Array.Copy(bytes, 7, padded, 0, len - 7);
            padded[len - 7] = 0x80;
            int total = ((len + 57 + 9 + 63) / 64) * 64 - 64;
            long bits = (len + 57L) * 8L;
            for (int i = 0; i < 8; i++) padded[total - 1 - i] = (byte)(bits >> (i * 8));
            int off = 0;
            while (off < total)
            {
                for (int i = 0; i < 16; i++) w[i] = ReadBE(padded, off + i * 4);
                Expand(w, 16);
                Compress(state, w, 0);
                off += 64;
            }
            byte[] digest = new byte[32];
            for (int i = 0; i < 32; i++) digest[i] = (byte)U(state[i / 4], 24 - 8 * (i % 4));
            int ka = ReadLE(digest, 0) | 1;
            int kb = ReadLE(digest, 4) | 1;
            int[] factors = { unchecked(ka * H("82893933")), unchecked(kb * H("82893933")) };
            int[] terms = new int[32];
            int[] offsets = new int[32];
            int count = 14;
            for (int i = 0; i < 14; i++)
            {
                terms[i] = unchecked(COEFFICIENTS[i][0] * factors[i % 2]);
                offsets[i] = COEFFICIENTS[i][1];
            }
            byte[] input = new byte[72];
            Array.Copy(bytes, 0, input, 1, len);
            int words = ((len + 1 + 7) / 8) * 2;
            for (int i = 0; i < words; i++)
            {
                int word = ReadLE(input, i * 4);
                terms[count] = unchecked(word * (i % 2 != 0 ? kb : ka));
                offsets[count] = unchecked(Swap(word) * (i % 2 != 0 ? H("C31713DB") : H("EF0569FB")));
                if (i == 0)
                {
                    terms[count] = unchecked(terms[count] + H("F2F90B1A") * factors[0]);
                    offsets[count] = unchecked(offsets[count] + 0x0B1A0000);
                }
                count++;
            }
            int swapAcc = 0, swapLast = 0, s = 0, acc = 0;
            for (int i = 0; i < count; i += 2)
            {
                int x = terms[i], y = terms[i + 1];
                int t1 = Swap(unchecked(offsets[i] + x));
                int q1 = unchecked(t1 * H("76F50F34"));
                swapAcc = unchecked(swapAcc + Swap(q1) * H("C3EFEA97") + q1);
                int t2 = Swap(unchecked(offsets[i + 1] + y));
                int q2 = unchecked(t2 * H("1881CE3C"));
                swapLast = unchecked(Swap(q2) * H("35BD1EC9") + q2);
                swapAcc = unchecked(swapAcc + swapLast);
                s = unchecked(s * ka + x);
                s = unchecked(Swap(s) * H("CF98B111"));
                s = unchecked(Swap(s) * H("87085B9F"));
                s = unchecked(Swap(s) * H("12CEB96D"));
                s = unchecked(Swap(s) * H("257E1D83"));
                acc = unchecked(acc + s);
                int t = unchecked(s * kb + y);
                t = unchecked(Swap(t) * H("A27416F5"));
                t = unchecked(Swap(t) * H("D38396FF"));
                s = unchecked(Swap(unchecked(Swap(t) * H("7C932B89"))) * H("BFA49F69"));
                acc = unchecked(acc + s);
            }
            int[] cs = { swapLast ^ s, swapAcc ^ acc };
            char[] hex = "0123456789ABCDEF".ToCharArray();
            StringBuilder result = new StringBuilder(81);
            for (int j = 0; j < 8; j++)
            {
                int v = U(cs[j / 4], 8 * (j % 4)) & 0xFF;
                result.Append(hex[v >> 4]).Append(hex[v & 0x0F]);
            }
            result.Append('-');
            for (int i = 0; i < digest.Length; i++)
            {
                int v = digest[i] & 0xFF;
                result.Append(hex[v >> 4]).Append(hex[v & 0x0F]);
            }
            return result.ToString();
        }
    }

    public sealed class EdgeVoiceOption
    {
        public string Id;
        public string Label;
        public string EnglishVoice;
        public EdgeVoiceOption(string id, string label, string englishVoice)
        {
            Id = id; Label = label; EnglishVoice = englishVoice;
        }
    }

    /// <summary>与 Android 端一致的四款常用 Edge 在线音色。</summary>
    public static class EdgeTtsOptions
    {
        public const string DefaultVoice = "zh-CN-XiaoxiaoNeural";
        public static readonly EdgeVoiceOption[] Voices = new[]
        {
            new EdgeVoiceOption("zh-CN-XiaoxiaoNeural", "晓晓 · 女声", "en-US-AriaNeural"),
            new EdgeVoiceOption("zh-CN-XiaoyiNeural", "晓伊 · 女声", "en-US-JennyNeural"),
            new EdgeVoiceOption("zh-CN-YunxiNeural", "云希 · 男声", "en-US-GuyNeural"),
            new EdgeVoiceOption("zh-CN-YunjianNeural", "云健 · 男声", "en-US-DavisNeural")
        };

        public static bool IsKnownVoice(string id)
        {
            if (string.IsNullOrEmpty(id)) return false;
            for (int i = 0; i < Voices.Length; i++)
            {
                if (Voices[i].Id == id || Voices[i].EnglishVoice == id) return true;
            }
            return false;
        }

        public static string Normalize(string id)
        {
            return IsKnownVoice(id) ? id : DefaultVoice;
        }

        /// <summary>界面始终展示中文音色；英文界面播报时映射到对应的英文 Edge 音色。</summary>
        public static string VoiceForLanguage(string id, bool english)
        {
            string normalized = Normalize(id);
            if (!english) return normalized;
            for (int i = 0; i < Voices.Length; i++)
            {
                if (Voices[i].Id == normalized) return Voices[i].EnglishVoice;
            }
            return normalized;
        }
    }

    /// <summary>用微软 voices/list 的 HTTP Date 头校正本机时钟偏差。</summary>
    public static class EdgeTtsClock
    {
        private const string VOICES_URL = "https://speech.platform.bing.com/consumer/speech/synthesize/readaloud/voices/list?trustedclienttoken=6A5AA1D4EAFF4E9FB37E23D68491D6F4";
        private static readonly object gate = new object();
        private static long skewTicks = 0L;
        private static bool synced = false;

        private static void Sync()
        {
            lock (gate)
            {
                if (synced) return;
                try
                {
                    HttpWebRequest req = (HttpWebRequest)WebRequest.Create(VOICES_URL);
                    req.Method = "GET";
                    req.Timeout = 3000;
                    req.ReadWriteTimeout = 3000;
                    req.UserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64)";
                    try { ServicePointManager.SecurityProtocol |= SecurityProtocolType.Tls12; } catch { }
                    using (HttpWebResponse resp = (HttpWebResponse)req.GetResponse())
                    {
                        string date = resp.Headers["Date"];
                        if (!string.IsNullOrEmpty(date))
                        {
                            DateTime server = DateTime.Parse(date, CultureInfo.InvariantCulture, DateTimeStyles.AdjustToUniversal | DateTimeStyles.AssumeUniversal);
                            long skewMs = (long)(server - DateTime.UtcNow).TotalMilliseconds;
                            skewTicks = skewMs * 10000L;
                            synced = true;
                        }
                    }
                }
                catch
                {
                    // 离线时保持 0 偏差；后续合成失败会回退到系统 TTS。
                }
            }
        }

        public static long GetAdjustedTicks()
        {
            if (!synced) Sync();
            return DateTime.UtcNow.ToFileTimeUtc() + skewTicks;
        }
    }

    /// <summary>
    /// 轻量 WebSocket 客户端（仅用于 Edge TTS）：.NET Framework 4.x 的 ClientWebSocket 不允许设置
    /// User-Agent / Origin / Cookie 等受限请求头，因此直接用 TcpClient + SslStream 实现最小握手与帧收发。
    /// 支持系统 HTTP 代理（CONNECT）。
    /// </summary>
    internal sealed class EdgeWebSocket : IDisposable
    {
        private TcpClient tcp;
        private Stream stream;
        private readonly byte[] mask = new byte[4];
        private readonly RandomNumberGenerator rng = RandomNumberGenerator.Create();

        public static EdgeWebSocket Connect(string host, int port, string pathAndQuery, List<KeyValuePair<string, string>> headers, int timeoutMs)
        {
            EdgeWebSocket ws = new EdgeWebSocket();
            try
            {
                ws.Open(host, port, pathAndQuery, headers, timeoutMs);
                return ws;
            }
            catch
            {
                ws.Dispose();
                throw;
            }
        }

        private static void ReadUntil(Stream s, string delimiter, int timeoutMs)
        {
            StringBuilder sb = new StringBuilder();
            DateTime deadline = DateTime.UtcNow.AddMilliseconds(timeoutMs);
            byte[] one = new byte[1];
            while (DateTime.UtcNow < deadline)
            {
                int n;
                try { n = s.Read(one, 0, 1); }
                catch (IOException) { throw new IOException("连接超时或已中断"); }
                if (n <= 0) throw new IOException("连接提前关闭");
                sb.Append((char)one[0]);
                if (sb.Length >= delimiter.Length && sb.ToString(sb.Length - delimiter.Length, delimiter.Length) == delimiter)
                    return;
                if (sb.Length > 65536) throw new IOException("响应头过长");
            }
            throw new IOException("连接超时");
        }

        private void Open(string host, int port, string pathAndQuery, List<KeyValuePair<string, string>> headers, int timeoutMs)
        {
            string connectHost = host;
            int connectPort = port;
            Uri proxyUri = null;
            try
            {
                IWebProxy proxy = WebRequest.GetSystemWebProxy();
                Uri target = new Uri("https://" + host + ":" + port);
                if (proxy != null && !proxy.IsBypassed(target))
                {
                    Uri candidate = proxy.GetProxy(target);
                    if (candidate != null && !string.Equals(candidate.Host, host, StringComparison.OrdinalIgnoreCase))
                        proxyUri = candidate;
                }
            }
            catch { }
            if (proxyUri != null)
            {
                connectHost = proxyUri.Host;
                connectPort = proxyUri.Port > 0 ? proxyUri.Port : 80;
            }

            tcp = new TcpClient();
            try
            {
                var connectTask = tcp.ConnectAsync(connectHost, connectPort);
                if (!connectTask.Wait(Math.Min(timeoutMs, 10000)))
                    throw new IOException("连接 Edge TTS 超时");
                if (connectTask.IsFaulted)
                    throw new IOException("无法连接 Edge TTS：" + (connectTask.Exception != null && connectTask.Exception.InnerException != null ? connectTask.Exception.InnerException.Message : "连接失败"));
            }
            catch (AggregateException ex)
            {
                throw new IOException("无法连接 Edge TTS：" + (ex.InnerException != null ? ex.InnerException.Message : ex.Message));
            }

            tcp.NoDelay = true;
            NetworkStream ns = tcp.GetStream();
            ns.ReadTimeout = timeoutMs;
            ns.WriteTimeout = timeoutMs;
            if (proxyUri != null)
            {
                string connectReq = "CONNECT " + host + ":" + port + " HTTP/1.1\r\nHost: " + host + ":" + port + "\r\nProxy-Connection: Keep-Alive\r\n\r\n";
                byte[] reqBytes = Encoding.ASCII.GetBytes(connectReq);
                ns.Write(reqBytes, 0, reqBytes.Length);
                // 代理 CONNECT 响应逐字节读取，避免吞掉后续 TLS 数据。
                ReadUntil(ns, "\r\n\r\n", timeoutMs);
            }

            SslStream ssl = new SslStream(ns, false);
            ssl.ReadTimeout = timeoutMs;
            ssl.WriteTimeout = timeoutMs;
            ssl.AuthenticateAsClient(host, null, SslProtocols.Tls12, false);
            stream = ssl;

            byte[] keyBytes = new byte[16];
            RandomNumberGenerator.Create().GetBytes(keyBytes);
            string key = Convert.ToBase64String(keyBytes);
            StringBuilder req = new StringBuilder();
            req.Append("GET ").Append(pathAndQuery).Append(" HTTP/1.1\r\n");
            req.Append("Host: ").Append(host).Append("\r\n");
            req.Append("Connection: Upgrade\r\n");
            req.Append("Upgrade: websocket\r\n");
            req.Append("Sec-WebSocket-Version: 13\r\n");
            req.Append("Sec-WebSocket-Key: ").Append(key).Append("\r\n");
            for (int i = 0; i < headers.Count; i++)
                req.Append(headers[i].Key).Append(": ").Append(headers[i].Value).Append("\r\n");
            req.Append("\r\n");
            byte[] reqData = Encoding.UTF8.GetBytes(req.ToString());
            stream.Write(reqData, 0, reqData.Length);
            stream.Flush();

            // 读取握手响应（逐字节，保证不消费帧数据）。
            StringBuilder resp = new StringBuilder();
            byte[] one = new byte[1];
            DateTime deadline = DateTime.UtcNow.AddMilliseconds(timeoutMs);
            while (DateTime.UtcNow < deadline)
            {
                int n;
                try { n = stream.Read(one, 0, 1); }
                catch (IOException) { throw new IOException("Edge TTS 握手超时或连接中断"); }
                if (n <= 0) throw new IOException("Edge TTS 握手时连接关闭");
                resp.Append((char)one[0]);
                if (resp.Length >= 4 && resp.ToString(resp.Length - 4, 4) == "\r\n\r\n") break;
                if (resp.Length > 65536) throw new IOException("Edge TTS 握手响应过长");
            }
            string response = resp.ToString();
            string statusLine = response.Split(new[] { "\r\n" }, StringSplitOptions.None)[0];
            if (statusLine.IndexOf(" 101", StringComparison.Ordinal) < 0)
            {
                string brief = statusLine.Length > 120 ? statusLine.Substring(0, 120) : statusLine;
                throw new IOException("Edge TTS 握手失败：" + brief);
            }
        }

        private void NextMask()
        {
            rng.GetBytes(mask);
        }

        public void SendText(string text)
        {
            SendFrame(0x1, Encoding.UTF8.GetBytes(text));
        }

        private void SendFrame(int opcode, byte[] payload)
        {
            using (MemoryStream frame = new MemoryStream())
            {
                frame.WriteByte((byte)(0x80 | (opcode & 0x0F)));
                int len = payload.Length;
                if (len <= 125)
                {
                    frame.WriteByte((byte)(0x80 | len));
                }
                else if (len <= 65535)
                {
                    frame.WriteByte(0x80 | 126);
                    frame.WriteByte((byte)((len >> 8) & 0xFF));
                    frame.WriteByte((byte)(len & 0xFF));
                }
                else
                {
                    frame.WriteByte(0x80 | 127);
                    ulong ulen = (ulong)len;
                    for (int i = 7; i >= 0; i--) frame.WriteByte((byte)((ulen >> (i * 8)) & 0xFF));
                }
                NextMask();
                frame.Write(mask, 0, 4);
                byte[] masked = new byte[len];
                for (int i = 0; i < len; i++) masked[i] = (byte)(payload[i] ^ mask[i & 3]);
                frame.Write(masked, 0, masked.Length);
                byte[] data = frame.ToArray();
                stream.Write(data, 0, data.Length);
                stream.Flush();
            }
        }

        private void ReadExact(byte[] buf, int count)
        {
            int got = 0;
            while (got < count)
            {
                int n = stream.Read(buf, got, count - got);
                if (n <= 0) throw new IOException("连接提前关闭（收到 EOF）");
                got += n;
            }
        }

        /// <summary>读取一条完整消息；返回消息类型（1 文本、2 二进制、8 关闭）。</summary>
        public int ReceiveMessage(out byte[] payload)
        {
            MemoryStream assembled = new MemoryStream();
            int messageOpcode = 0;
            while (true)
            {
                byte[] head = new byte[2];
                ReadExact(head, 2);
                bool fin = (head[0] & 0x80) != 0;
                int opcode = head[0] & 0x0F;
                bool masked = (head[1] & 0x80) != 0;
                long len = head[1] & 0x7F;
                if (len == 126)
                {
                    byte[] ext = new byte[2];
                    ReadExact(ext, 2);
                    len = ((long)ext[0] << 8) | ext[1];
                }
                else if (len == 127)
                {
                    byte[] ext = new byte[8];
                    ReadExact(ext, 8);
                    ulong ulen = 0;
                    for (int i = 0; i < 8; i++) ulen = (ulen << 8) | ext[i];
                    if (ulen > 8UL * 1024 * 1024) throw new IOException("Edge TTS 数据帧过大");
                    len = (long)ulen;
                }
                byte[] frameMask = null;
                if (masked)
                {
                    frameMask = new byte[4];
                    ReadExact(frameMask, 4);
                }
                byte[] data = new byte[(int)len];
                if (len > 0) ReadExact(data, (int)len);
                if (masked)
                    for (int i = 0; i < data.Length; i++) data[i] ^= frameMask[i & 3];

                if (opcode == 0x9)
                {
                    SendFrame(0xA, data);
                    continue;
                }
                if (opcode == 0xA) continue;
                if (opcode == 0x8)
                {
                    int closeCode = data.Length >= 2 ? ((data[0] & 0xFF) << 8) | (data[1] & 0xFF) : 0;
                    string reason = data.Length > 2 ? Encoding.UTF8.GetString(data, 2, data.Length - 2) : "";
                    throw new IOException("Edge TTS 服务关闭连接（" + closeCode + (reason.Length > 0 ? "：" + reason : "") + "）");
                }
                if (opcode != 0) messageOpcode = opcode;
                assembled.Write(data, 0, data.Length);
                if (fin)
                {
                    payload = assembled.ToArray();
                    return messageOpcode;
                }
            }
        }

        public void Dispose()
        {
            try { if (stream != null) stream.Dispose(); } catch { }
            try { if (tcp != null) tcp.Close(); } catch { }
            try { rng.Dispose(); } catch { }
        }
    }

    /// <summary>Edge TTS 在线客户端（非官方接口，可能限流/变更；失败由调用方回退到系统 TTS）。</summary>
    public static class EdgeTtsClient
    {
        private const string TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4";
        private const string CHROMIUM_FULL_VERSION = "143.0.3650.75";
        private const string SEC_MS_GEC_VERSION = "2-" + CHROMIUM_FULL_VERSION;
        public const string DefaultMp3Format = "audio-24khz-48kbitrate-mono-mp3";
        public const string DefaultWavFormat = "riff-24khz-16bit-mono-pcm";

        public static byte[] SynthesizeBytes(string text, string voice)
        {
            return SynthesizeBytes(text, voice, DefaultWavFormat);
        }

        public static byte[] SynthesizeBytes(string text, string voice, string outputFormat)
        {
            string cleanText = Sanitize(text);
            string cleanVoice = EdgeTtsOptions.IsKnownVoice(voice) ? voice : EdgeTtsOptions.DefaultVoice;
            string gec = EdgeGec.GenerateToken(EdgeTtsClock.GetAdjustedTicks());
            string connectionId = Guid.NewGuid().ToString("N");
            string path = "/consumer/speech/synthesize/readaloud/edge/v1" +
                "?TrustedClientToken=" + TRUSTED_CLIENT_TOKEN +
                "&ConnectionId=" + connectionId +
                "&Sec-MS-GEC=" + gec +
                "&Sec-MS-GEC-Version=" + SEC_MS_GEC_VERSION;
            string requestId = Guid.NewGuid().ToString("N");
            string timestamp = DateTime.UtcNow.ToString("ddd MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", CultureInfo.InvariantCulture);
            string muid = Guid.NewGuid().ToString("N").ToUpperInvariant();

            List<KeyValuePair<string, string>> headers = new List<KeyValuePair<string, string>>
            {
                new KeyValuePair<string, string>("Pragma", "no-cache"),
                new KeyValuePair<string, string>("Cache-Control", "no-cache"),
                new KeyValuePair<string, string>("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold"),
                new KeyValuePair<string, string>("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + CHROMIUM_FULL_VERSION + " Safari/537.36 Edg/" + CHROMIUM_FULL_VERSION),
                new KeyValuePair<string, string>("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8"),
                new KeyValuePair<string, string>("Cookie", "muid=" + muid + ";")
            };

            string config = "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"},\"outputFormat\":\"" + outputFormat + "\"}}}}";
            string ssmlLang = cleanVoice.StartsWith("en-", StringComparison.OrdinalIgnoreCase) ? "en-US" : "zh-CN";
            string ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='" + ssmlLang + "'>" +
                "<voice name='" + cleanVoice + "'><prosody pitch='+0Hz' rate='+0%' volume='+0%'>" +
                EscapeXml(cleanText) + "</prosody></voice></speak>";

            using (EdgeWebSocket ws = EdgeWebSocket.Connect("speech.platform.bing.com", 443, path, headers, 20000))
            {
                ws.SendText("X-Timestamp:" + timestamp + "\r\n" +
                    "Content-Type:application/json; charset=utf-8\r\n" +
                    "Path:speech.config\r\n\r\n" + config + "\r\n");
                ws.SendText("X-Timestamp:" + timestamp + "\r\n" +
                    "Content-Type:application/ssml+xml\r\n" +
                    "X-RequestId:" + requestId + "\r\n" +
                    "Path:ssml\r\n\r\n" + ssml);

                MemoryStream audio = new MemoryStream();
                bool done = false;
                while (!done)
                {
                    byte[] message;
                    int type = ws.ReceiveMessage(out message);
                    if (type == 8)
                        throw new IOException("Edge TTS 连接提前关闭");
                    if (type == 1)
                    {
                        string s = Encoding.UTF8.GetString(message);
                        if (s.Contains("Path:turn.end")) done = true;
                    }
                    else if (type == 2 && message.Length >= 2)
                    {
                        int headerLen = ((message[0] & 0xFF) << 8) | (message[1] & 0xFF);
                        if (headerLen >= 0 && 2 + headerLen <= message.Length)
                        {
                            string header = Encoding.UTF8.GetString(message, 2, headerLen);
                            if (header.Contains("Path:audio"))
                                audio.Write(message, 2 + headerLen, message.Length - 2 - headerLen);
                        }
                    }
                }
                byte[] result = audio.ToArray();
                if (result.Length <= 1024) throw new IOException("Edge TTS 未返回有效音频");
                return result;
            }
        }

        private static string Sanitize(string input)
        {
            string trimmed = (input ?? "").Trim();
            if (trimmed.Length > 800) trimmed = trimmed.Substring(0, 800);
            StringBuilder sb = new StringBuilder(trimmed.Length);
            for (int i = 0; i < trimmed.Length; i++)
            {
                char ch = trimmed[i];
                if (ch == '\n' || ch == '\r' || ch == '\t' || (int)ch >= 0x20) sb.Append(ch);
            }
            string clean = sb.ToString().Trim();
            return clean.Length == 0 ? "你好" : clean;
        }

        private static string EscapeXml(string s)
        {
            StringBuilder sb = new StringBuilder(s.Length + 16);
            for (int i = 0; i < s.Length; i++)
            {
                char ch = s[i];
                switch (ch)
                {
                    case '&': sb.Append("&amp;"); break;
                    case '<': sb.Append("&lt;"); break;
                    case '>': sb.Append("&gt;"); break;
                    case '"': sb.Append("&quot;"); break;
                    case '\'': sb.Append("&apos;"); break;
                    default: sb.Append(ch); break;
                }
            }
            return sb.ToString();
        }
    }
}
