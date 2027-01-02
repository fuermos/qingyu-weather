using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Media;
using System.Reflection;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
using System.Text;
using System.Threading;
using System.Windows.Media;
using System.Windows.Threading;

namespace QingyuWeatherDesktop
{
    /// <summary>
    /// 语音播报：系统 TTS（WidgetForm 内）、内置 mili-tts 离线精修九音色、Edge TTS 在线四音色。
    /// 引擎/音色配置与 Android 端保持一致（system / edge / mili，ttsVoice，ttsMiliVoice）。
    /// </summary>
    public static class VoiceTts
    {
        public const string EngineSystem = "system";
        public const string EngineEdge = "edge";
        public const string EngineMili = "mili";
        public const string DefaultEdgeVoice = "zh-CN-XiaoxiaoNeural";
        public const string DefaultMiliVoice = "suqing";

        public sealed class VoiceOption
        {
            public string Id;
            public string Label;
            public VoiceOption(string id, string label) { Id = id; Label = label; }
        }

        public static readonly VoiceOption[] MiliVoices = new[]
        {
            new VoiceOption("suqing", "苏晴 · 女声"),
            new VoiceOption("linxi", "林溪 · 女声"),
            new VoiceOption("luchuan", "陆川 · 男声"),
            new VoiceOption("anchor_m", "新闻播音男声 · 男声"),
            new VoiceOption("vivian", "薇薇安 Vivian · 女声"),
            new VoiceOption("serena", "瑟琳娜 Serena · 女声"),
            new VoiceOption("sharp_f", "干练职场女声 · 女声"),
            new VoiceOption("night_f", "深夜电台女声 · 女声"),
            new VoiceOption("child_m", "童声小男孩 · 男童")
        };

        public static string NormalizeEngine(string id)
        {
            if (id == EngineEdge) return EngineEdge;
            if (id == EngineMili) return EngineMili;
            return EngineSystem;
        }

        public static string NormalizeEdgeVoice(string id)
        {
            return EdgeTtsOptions.Normalize(id);
        }

        public static string NormalizeMiliVoice(string id)
        {
            if (!string.IsNullOrEmpty(id))
            {
                for (int i = 0; i < MiliVoices.Length; i++)
                {
                    if (MiliVoices[i].Id == id) return id;
                }
            }
            return DefaultMiliVoice;
        }

        public static string MiliVoiceLabel(string id)
        {
            string normalized = NormalizeMiliVoice(id);
            for (int i = 0; i < MiliVoices.Length; i++)
            {
                if (MiliVoices[i].Id == normalized) return MiliVoices[i].Label;
            }
            return MiliVoices[0].Label;
        }

        public static string EdgeVoiceLabel(string id)
        {
            string normalized = NormalizeEdgeVoice(id);
            for (int i = 0; i < EdgeTtsOptions.Voices.Length; i++)
            {
                if (EdgeTtsOptions.Voices[i].Id == normalized) return EdgeTtsOptions.Voices[i].Label;
            }
            return EdgeTtsOptions.Voices[0].Label;
        }

        /// <summary>当前音色摘要（中文，供菜单标题/提示使用；界面层再交给 Loc.T 翻译）。</summary>
        public static string EngineSummaryZh(string engine, string edgeVoice, string miliVoice)
        {
            string e = NormalizeEngine(engine);
            if (e == EngineMili) return "内置精修（离线）· " + MiliVoiceLabel(miliVoice);
            if (e == EngineEdge) return "Edge 在线音色 · " + EdgeVoiceLabel(edgeVoice);
            return "系统语音（离线）";
        }

        // ---------------- 内置 mili-tts 离线语音 ----------------

        private sealed class ModelFile
        {
            public string Resource;
            public string FileName;
            public long Size;
            public string Sha256;
            public ModelFile(string resource, string fileName, long size, string sha256)
            {
                Resource = resource; FileName = fileName; Size = size; Sha256 = sha256;
            }
        }

        private sealed class MiliVoiceSpec
        {
            public VoiceOption Option;
            public ModelFile Film;
            public MiliVoiceSpec(VoiceOption option, ModelFile film) { Option = option; Film = film; }
        }

        private static readonly ModelFile TrunkModel = new ModelFile(
            "mili_tts_trunk.gguf", "mili-tts-zh-en-v0.3.0-trunk-pn1p0-q8_0.gguf", 5067648L,
            "7d906c8c849f80d1bec8a5b61e368c3bcbd0ac3d2d1cdcf8dfcf5fe550d3b5a6");
        private static readonly ModelFile YomiModel = new ModelFile(
            "mili_tts_yomi.gguf", "mili-yomi-zh-q8_0.gguf", 3003648L,
            "3b0047ca00e52fbb7b19c74f8d8ccabff23720aa92dfbd1479df695614a54003");

        private static readonly MiliVoiceSpec[] MiliSpecs = new[]
        {
            new MiliVoiceSpec(MiliVoices[0], new ModelFile("mili_tts_film_suqing.gguf", "mili-tts-zh-en-v0.3.0-suqing-pn1p0-q8_0.film.gguf", 128992L, "0bda8bbb64a0ef5a8d24eca13f08332145273f5da3faa57625a42e9263547c08")),
            new MiliVoiceSpec(MiliVoices[1], new ModelFile("mili_tts_film_linxi.gguf", "mili-tts-zh-en-v0.3.0-linxi-pn1p0-q8_0.film.gguf", 128992L, "7165b0314f631c36df56e6b89367e212087c939e13638d444d749d0fd1bae85b")),
            new MiliVoiceSpec(MiliVoices[2], new ModelFile("mili_tts_film_luchuan.gguf", "mili-tts-zh-en-v0.3.0-luchuan-pn1p0-q8_0.film.gguf", 128992L, "6e58988e787758a763e47332b47d80ca2c78d8492eabbaed4d6e4835bc118df6")),
            new MiliVoiceSpec(MiliVoices[3], new ModelFile("mili_tts_film_anchor_m.gguf", "mili-tts-zh-en-v0.3.0-anchor_m-pn1p0-q8_0.film.gguf", 129024L, "5069e8a5706aadedf32da85cce6d3bc2bcd21037612328b31a0f4d65d8ca3573")),
            new MiliVoiceSpec(MiliVoices[4], new ModelFile("mili_tts_film_vivian.gguf", "mili-tts-zh-en-v0.3.0-vivian-pn1p0-q8_0.film.gguf", 128992L, "d03fc5f8bd3e40ae16a283ac2eecf2c272847ce546067bca3514df01db4ce84f")),
            new MiliVoiceSpec(MiliVoices[5], new ModelFile("mili_tts_film_serena.gguf", "mili-tts-zh-en-v0.3.0-serena-pn1p0-q8_0.film.gguf", 128992L, "58601f248f8b1ee3cd320932b0e182e0b9debc59611f54e1c095e0546a461dde")),
            new MiliVoiceSpec(MiliVoices[6], new ModelFile("mili_tts_film_sharp_f.gguf", "mili-tts-zh-en-v0.3.0-sharp_f-pn1p0-q8_0.film.gguf", 128992L, "bb68b7f04ca54d498fa7c9672ac543404c90ff114b6e23bdc119938d322f0f7d")),
            new MiliVoiceSpec(MiliVoices[7], new ModelFile("mili_tts_film_night_f.gguf", "mili-tts-zh-en-v0.3.0-night_f-pn1p0-q8_0.film.gguf", 128992L, "c7140749ea61965ff7c61fcf5636d9397ea9747be6f070343b0219922957aa1c")),
            new MiliVoiceSpec(MiliVoices[8], new ModelFile("mili_tts_film_child_m.gguf", "mili-tts-zh-en-v0.3.0-child_m-pn1p0-q8_0.film.gguf", 128992L, "61346860cfd471680eade90db011803c201f266584358ac69fbe7e9612fc08cb"))
        };

        private const string MiliDllResource = "mili_tts_lib.dll";
        private const string MiliDllFileName = "mili_tts.dll";
        private const string MiliVersionDir = "v0.3.1";

        private static readonly object miliGate = new object();
        private static bool miliModelsReady = false;
        private static IntPtr miliDllHandle = IntPtr.Zero;
        private static MiliSynthesizeFn miliSynthesize;
        private static MiliFreeBufferFn miliFreeBuffer;
        private static MiliFreeStringFn miliFreeString;

        [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
        private delegate int MiliSynthesizeFn(byte[] trunkUtf8, byte[] filmUtf8, byte[] yomiUtf8, byte[] textUtf8, out IntPtr outBuf, out UIntPtr outLen, out IntPtr errOut);

        [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
        private delegate void MiliFreeBufferFn(IntPtr buf, UIntPtr len);

        [UnmanagedFunctionPointer(CallingConvention.Cdecl)]
        private delegate void MiliFreeStringFn(IntPtr str);

        [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode, EntryPoint = "LoadLibraryW")]
        private static extern IntPtr LoadLibraryW(string lpFileName);

        [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Ansi, ExactSpelling = true)]
        private static extern IntPtr GetProcAddress(IntPtr hModule, string procName);

        private static string MiliDir()
        {
            return Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "QingyuWeatherDesktop", "mili_tts", MiliVersionDir);
        }

        private static string TtsCacheDir()
        {
            string dir = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                "QingyuWeatherDesktop", "tts");
            Directory.CreateDirectory(dir);
            return dir;
        }

        private static string ExpectedMiliMarker()
        {
            StringBuilder sb = new StringBuilder("mili-tts-v0.3.1-win");
            sb.Append('|').Append(TrunkModel.FileName).Append(':').Append(TrunkModel.Size).Append(':').Append(TrunkModel.Sha256);
            sb.Append('|').Append(YomiModel.FileName).Append(':').Append(YomiModel.Size).Append(':').Append(YomiModel.Sha256);
            foreach (MiliVoiceSpec v in MiliSpecs)
                sb.Append('|').Append(v.Film.FileName).Append(':').Append(v.Film.Size).Append(':').Append(v.Film.Sha256);
            return sb.ToString();
        }

        private static string Sha256Hex(byte[] data)
        {
            using (SHA256 sha = SHA256.Create())
            {
                byte[] digest = sha.ComputeHash(data);
                StringBuilder sb = new StringBuilder(digest.Length * 2);
                for (int i = 0; i < digest.Length; i++) sb.Append(digest[i].ToString("x2"));
                return sb.ToString();
            }
        }

        private static string Sha256File(string path)
        {
            using (SHA256 sha = SHA256.Create())
            using (FileStream fs = File.OpenRead(path))
            {
                byte[] digest = sha.ComputeHash(fs);
                StringBuilder sb = new StringBuilder(digest.Length * 2);
                for (int i = 0; i < digest.Length; i++) sb.Append(digest[i].ToString("x2"));
                return sb.ToString();
            }
        }

        private static string Sha256Text(string text)
        {
            return Sha256Hex(Encoding.UTF8.GetBytes(text ?? ""));
        }

        private static void EnsureMiliDllExtracted(string dir)
        {
            Assembly asm = Assembly.GetExecutingAssembly();
            string dllTarget = Path.Combine(dir, MiliDllFileName);
            using (Stream res = asm.GetManifestResourceStream(MiliDllResource))
            {
                if (res == null) throw new InvalidOperationException("内置离线语音引擎资源缺失：" + MiliDllResource);
                bool dllOk = false;
                if (File.Exists(dllTarget))
                {
                    try { dllOk = new FileInfo(dllTarget).Length == res.Length; } catch { dllOk = false; }
                }
                if (dllOk) return;
                string tmp = dllTarget + "." + Process.GetCurrentProcess().Id + ".tmp";
                using (FileStream fs = new FileStream(tmp, FileMode.Create, FileAccess.Write, FileShare.None))
                    res.CopyTo(fs);
                if (File.Exists(dllTarget)) File.Delete(dllTarget);
                File.Move(tmp, dllTarget);
            }
        }

        private static void ExtractMiliModelsIfNeeded(string dir)
        {
            Directory.CreateDirectory(dir);
            string markerPath = Path.Combine(dir, ".ready");
            string expected = ExpectedMiliMarker();
            bool valid = false;
            try
            {
                if (File.Exists(markerPath) && File.ReadAllText(markerPath, Encoding.UTF8) == expected)
                {
                    valid = true;
                    if (!File.Exists(Path.Combine(dir, TrunkModel.FileName)) || !File.Exists(Path.Combine(dir, YomiModel.FileName)))
                        valid = false;
                    for (int i = 0; valid && i < MiliSpecs.Length; i++)
                        if (!File.Exists(Path.Combine(dir, MiliSpecs[i].Film.FileName))) valid = false;
                }
            }
            catch { valid = false; }

            if (!valid)
            {
                Assembly asm = Assembly.GetExecutingAssembly();
                ModelFile[] files = new ModelFile[MiliSpecs.Length + 2];
                files[0] = TrunkModel;
                files[1] = YomiModel;
                for (int i = 0; i < MiliSpecs.Length; i++) files[i + 2] = MiliSpecs[i].Film;
                for (int i = 0; i < files.Length; i++)
                {
                    ModelFile f = files[i];
                    string target = Path.Combine(dir, f.FileName);
                    bool fileOk = false;
                    if (File.Exists(target))
                    {
                        try
                        {
                            FileInfo fi = new FileInfo(target);
                            fileOk = fi.Length == f.Size && string.Equals(Sha256File(target), f.Sha256, StringComparison.OrdinalIgnoreCase);
                        }
                        catch { fileOk = false; }
                    }
                    if (fileOk) continue;

                    using (Stream res = asm.GetManifestResourceStream(f.Resource))
                    {
                        if (res == null) throw new InvalidOperationException("内置离线语音模型资源缺失：" + f.Resource);
                        using (MemoryStream ms = new MemoryStream())
                        {
                            res.CopyTo(ms);
                            byte[] bytes = ms.ToArray();
                            if (bytes.Length != f.Size || !string.Equals(Sha256Hex(bytes), f.Sha256, StringComparison.OrdinalIgnoreCase))
                                throw new InvalidOperationException("内置离线语音模型校验失败：" + f.FileName);
                            string tmp = target + "." + Process.GetCurrentProcess().Id + ".tmp";
                            File.WriteAllBytes(tmp, bytes);
                            if (File.Exists(target)) File.Delete(target);
                            File.Move(tmp, target);
                        }
                    }
                }
                File.WriteAllText(markerPath, expected, new UTF8Encoding(false));
            }

            // 原生库独立校验：即使模型已就绪，也要确保 DLL 存在且与内嵌资源大小一致。
            EnsureMiliDllExtracted(dir);
        }

        private static void LoadMiliLibrary(string dir)
        {
            if (miliDllHandle != IntPtr.Zero) return;
            if (!Environment.Is64BitProcess)
                throw new PlatformNotSupportedException("内置离线语音仅支持 64 位 Windows");
            string dllPath = Path.Combine(dir, MiliDllFileName);
            IntPtr h = LoadLibraryW(dllPath);
            if (h == IntPtr.Zero)
                throw new InvalidOperationException("加载内置离线语音引擎失败（错误码 " + Marshal.GetLastWin32Error() + "）");
            IntPtr pSynth = GetProcAddress(h, "mili_tts_synthesize_wav");
            IntPtr pFreeBuf = GetProcAddress(h, "mili_tts_free_buffer");
            IntPtr pFreeStr = GetProcAddress(h, "mili_tts_free_string");
            if (pSynth == IntPtr.Zero || pFreeBuf == IntPtr.Zero || pFreeStr == IntPtr.Zero)
            {
                throw new InvalidOperationException("内置离线语音引擎缺少导出函数");
            }
            miliSynthesize = (MiliSynthesizeFn)Marshal.GetDelegateForFunctionPointer(pSynth, typeof(MiliSynthesizeFn));
            miliFreeBuffer = (MiliFreeBufferFn)Marshal.GetDelegateForFunctionPointer(pFreeBuf, typeof(MiliFreeBufferFn));
            miliFreeString = (MiliFreeStringFn)Marshal.GetDelegateForFunctionPointer(pFreeStr, typeof(MiliFreeStringFn));
            miliDllHandle = h;
        }

        private static void EnsureMiliReady()
        {
            if (miliModelsReady && miliDllHandle != IntPtr.Zero) return;
            string dir = MiliDir();
            ExtractMiliModelsIfNeeded(dir);
            LoadMiliLibrary(dir);
            miliModelsReady = true;
        }

        private static byte[] Utf8Z(string s)
        {
            byte[] raw = Encoding.UTF8.GetBytes(s ?? "");
            byte[] z = new byte[raw.Length + 1];
            Array.Copy(raw, z, raw.Length);
            return z;
        }

        private static string ReadUtf8Z(IntPtr ptr, int maxBytes)
        {
            if (ptr == IntPtr.Zero) return "";
            int len = 0;
            while (len < maxBytes && Marshal.ReadByte(ptr, len) != 0) len++;
            if (len == 0) return "";
            byte[] bytes = new byte[len];
            Marshal.Copy(ptr, bytes, 0, len);
            return Encoding.UTF8.GetString(bytes);
        }

        private static string GetMiliWavFile(string text, string voiceId)
        {
            string voice = NormalizeMiliVoice(voiceId);
            string clean = (text ?? "").Trim();
            if (clean.Length == 0) throw new InvalidOperationException("播报文本为空");
            string cacheDir = TtsCacheDir();
            string cachePath = Path.Combine(cacheDir, "mili_" + voice + "_" + Sha256Text(voice + "|" + clean).Substring(0, 32) + ".wav");
            if (File.Exists(cachePath) && new FileInfo(cachePath).Length > 1024) return cachePath;

            lock (miliGate)
            {
                if (File.Exists(cachePath) && new FileInfo(cachePath).Length > 1024) return cachePath;
                EnsureMiliReady();
                string dir = MiliDir();
                string filmName = null;
                for (int i = 0; i < MiliSpecs.Length; i++)
                    if (MiliSpecs[i].Option.Id == voice) filmName = MiliSpecs[i].Film.FileName;
                if (filmName == null) filmName = MiliSpecs[0].Film.FileName;

                IntPtr outBuf = IntPtr.Zero, errOut = IntPtr.Zero;
                UIntPtr outLen = UIntPtr.Zero;
                int rc;
                try
                {
                    rc = miliSynthesize(
                        Utf8Z(Path.Combine(dir, TrunkModel.FileName)),
                        Utf8Z(Path.Combine(dir, filmName)),
                        Utf8Z(Path.Combine(dir, YomiModel.FileName)),
                        Utf8Z(clean),
                        out outBuf, out outLen, out errOut);
                }
                catch (Exception ex)
                {
                    throw new InvalidOperationException("内置离线语音调用失败：" + ex.Message, ex);
                }
                if (rc != 0)
                {
                    string msg = ReadUtf8Z(errOut, 4096);
                    if (errOut != IntPtr.Zero) { try { miliFreeString(errOut); } catch { } }
                    throw new InvalidOperationException("内置离线语音合成失败：" + (msg.Length > 0 ? msg : ("错误码 " + rc)));
                }
                try
                {
                    int len = (int)outLen.ToUInt64();
                    if (len <= 1024) throw new InvalidOperationException("内置离线语音未返回有效音频");
                    byte[] wav = new byte[len];
                    Marshal.Copy(outBuf, wav, 0, len);
                    if (wav[0] != (byte)'R' || wav[1] != (byte)'I' || wav[2] != (byte)'F' || wav[3] != (byte)'F')
                        throw new InvalidOperationException("内置离线语音返回了无效 WAV 数据");
                    string tmp = cachePath + "." + Process.GetCurrentProcess().Id + ".tmp";
                    File.WriteAllBytes(tmp, wav);
                    if (File.Exists(cachePath)) File.Delete(cachePath);
                    File.Move(tmp, cachePath);
                    return cachePath;
                }
                finally
                {
                    if (outBuf != IntPtr.Zero) { try { miliFreeBuffer(outBuf, outLen); } catch { } }
                }
            }
        }

        public static void SpeakMili(string text, string miliVoice)
        {
            string wavPath = GetMiliWavFile(text, miliVoice);
            using (SoundPlayer player = new SoundPlayer(wavPath))
            {
                player.Load();
                player.PlaySync();
            }
        }

        // ---------------- Edge 在线语音 ----------------

        private static readonly object edgeGate = new object();

        private static string GetEdgeMp3File(string text, string voiceId, bool english)
        {
            string clean = (text ?? "").Trim();
            if (clean.Length > 800) clean = clean.Substring(0, 800);
            if (clean.Length == 0) throw new InvalidOperationException("播报文本为空");
            string actualVoice = EdgeTtsOptions.VoiceForLanguage(voiceId, english);
            string cacheDir = TtsCacheDir();
            string cachePath = Path.Combine(cacheDir, "edge_" + actualVoice.Replace('-', '_') + "_" + Sha256Text(actualVoice + "|" + clean).Substring(0, 32) + ".mp3");
            if (File.Exists(cachePath) && new FileInfo(cachePath).Length > 1024) return cachePath;
            lock (edgeGate)
            {
                if (File.Exists(cachePath) && new FileInfo(cachePath).Length > 1024) return cachePath;
                byte[] data = EdgeTtsClient.SynthesizeBytes(clean, actualVoice, EdgeTtsClient.DefaultMp3Format);
                if (data.Length <= 1024) throw new InvalidOperationException("Edge 在线语音未返回有效音频");
                string tmp = cachePath + "." + Process.GetCurrentProcess().Id + ".tmp";
                File.WriteAllBytes(tmp, data);
                if (File.Exists(cachePath)) File.Delete(cachePath);
                File.Move(tmp, cachePath);
                return cachePath;
            }
        }

        private sealed class Mp3PlaybackState
        {
            public string Path;
            public DateTime Deadline;
            public Exception Error;
            public readonly ManualResetEvent Done = new ManualResetEvent(false);
        }

        private static void PlayMp3OnSta(object stateObj)
        {
            Mp3PlaybackState st = (Mp3PlaybackState)stateObj;
            MediaPlayer player = null;
            DispatcherTimer timer = null;
            try
            {
                Dispatcher dispatcher = Dispatcher.CurrentDispatcher;
                player = new MediaPlayer();
                DispatcherFrame frame = new DispatcherFrame();
                player.MediaEnded += delegate { frame.Continue = false; };
                player.MediaFailed += delegate(object sender, System.Windows.Media.ExceptionEventArgs e)
                {
                    st.Error = new InvalidOperationException("MP3 播放失败：" + (e.ErrorException != null ? e.ErrorException.Message : "未知错误"));
                    frame.Continue = false;
                };
                timer = new DispatcherTimer(DispatcherPriority.Background, dispatcher);
                timer.Interval = TimeSpan.FromMilliseconds(200);
                timer.Tick += delegate
                {
                    if (DateTime.UtcNow > st.Deadline)
                    {
                        st.Error = new TimeoutException("Edge 在线语音播放超时");
                        frame.Continue = false;
                    }
                };
                timer.Start();
                player.Open(new Uri(st.Path));
                player.Volume = 1.0;
                player.Play();
                Dispatcher.PushFrame(frame);
            }
            catch (Exception ex)
            {
                st.Error = ex;
            }
            finally
            {
                try { if (timer != null) timer.Stop(); } catch { }
                try { if (player != null) { player.Stop(); player.Close(); } } catch { }
                try { st.Done.Set(); } catch { }
            }
        }

        private static void PlayMp3File(string path, int timeoutMs)
        {
            Mp3PlaybackState st = new Mp3PlaybackState();
            st.Path = path;
            st.Deadline = DateTime.UtcNow.AddMilliseconds(timeoutMs);
            Thread thread = new Thread(PlayMp3OnSta);
            thread.IsBackground = true;
            thread.SetApartmentState(ApartmentState.STA);
            thread.Start(st);
            if (!st.Done.WaitOne(timeoutMs + 3000))
                throw new TimeoutException("Edge 在线语音播放超时");
            if (st.Error != null) throw st.Error;
        }

        public static void SpeakEdge(string text, string edgeVoice, bool english)
        {
            string mp3 = GetEdgeMp3File(text, edgeVoice, english);
            PlayMp3File(mp3, 60000);
        }
    }
}
