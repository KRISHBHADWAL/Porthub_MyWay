"""Check the Android video adapter without game data or a Unity installation."""
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


class AndroidVideoTest(unittest.TestCase):
    def test_external_sampler_is_fragment_only(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            shutil.copy(Path(__file__).resolve().parents[1] / 'patcher/Video.cs', root)
            (root / 'VideoTest.csproj').write_text("""<Project Sdk="Microsoft.NET.Sdk">
                <PropertyGroup>
                    <OutputType>Exe</OutputType>
                    <TargetFramework>net9.0</TargetFramework>
                    <ImplicitUsings>enable</ImplicitUsings>
                    <Nullable>enable</Nullable>
                </PropertyGroup>
            </Project>""")
            (root / 'Test.cs').write_text(r'''
using System.Text;
static partial class Gles3
{
    static byte[] Mapping(long target)
    {
        using var stream = new MemoryStream();
        using var writer = new BinaryWriter(stream);
        writer.Write(2);
        foreach (var (name, id) in new[] { ("Hidden/VideoDecode", 42L), ("Hidden/VideoDecodeAndroid", target) })
        {
            writer.Write(id == 0 ? 0 : 2);
            writer.Write(id);
            writer.Write(name.Length);
            writer.Write(Encoding.ASCII.GetBytes(name));
            while (stream.Length % 4 != 0) writer.Write((byte)0);
        }
        return stream.ToArray();
    }

    static int Main()
    {
        var map = Mapping(0);
        MapVideo(map, 42);
        if (!map.SequenceEqual(Mapping(42))) return 6;
        foreach (var (source, dest) in new[] { (41, 0), (42, 84) })
        {
            var invalidMap = Mapping(dest);
            try { MapVideo(invalidMap, source); return 7; }
            catch (InvalidDataException) { }
            if (!invalidMap.SequenceEqual(Mapping(dest))) return 8;
        }
        if (VideoPass("Flip_RGBA_To_RGBA") != "RGBAExternal_To_RGBA") return 1;
        if (VideoPass("Flip_RGBASplit_To_RGBA") != "RGBASplitExternal_To_RGBA") return 2;
        if (VideoPass("YCbCr_To_RGB1") != null) return 3;
        const string vertex = "#ifdef VERTEX\n#version 300 es\nuniform highp sampler2D _MainTex;\n#endif\n";
        const string fragment = "#ifdef FRAGMENT\n#version 300 es\n";
        const string other = "uniform highp sampler2D _Other;\n";
        var code = vertex + fragment + other + "uniform highp sampler2D _MainTex;\n#endif\n";
        var changed = Encoding.UTF8.GetString(ExternalVideo(Encoding.UTF8.GetBytes(code.Replace("\n", "\r\n"))));
        if (changed != vertex + fragment + "#extension GL_OES_EGL_image_external_essl3 : require\n"
            + other + "uniform highp samplerExternalOES _MainTex;\n#endif\n") return 4;
        foreach (var invalid in new[] { vertex, vertex + fragment + other })
        {
            try { ExternalVideo(Encoding.UTF8.GetBytes(invalid)); return 5; }
            catch (InvalidDataException) { }
        }
        return 0;
    }
}
''')
            subprocess.run(['dotnet', 'run', '-c', 'Release'], cwd=root, check=True)


if __name__ == '__main__':
    unittest.main()
