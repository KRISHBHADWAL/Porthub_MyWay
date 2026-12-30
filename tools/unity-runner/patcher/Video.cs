using System.Text;
using System.Buffers.Binary;

static partial class Gles3
{
    // Unity 2022 ScriptMapper starts with an array of (PPtr, aligned string).
    // Only fill an empty Android slot, pointing at the existing decoder object.
    static void MapVideo(byte[] data, long pathId)
    {
        int count = BinaryPrimitives.ReadInt32LittleEndian(data);
        int at = 4, source = -1, target = -1;
        for (int i = 0; i < count; i++)
        {
            var item = data.AsSpan(at);
            int length = BinaryPrimitives.ReadInt32LittleEndian(item[12..]);
            var name = item.Slice(16, length);
            if (name.SequenceEqual("Hidden/VideoDecode"u8) &&
                BinaryPrimitives.ReadInt64LittleEndian(item[4..]) == pathId) source = at;
            if (name.SequenceEqual("Hidden/VideoDecodeAndroid"u8)) target = at;
            at = checked(at + 16 + ((length + 3) & ~3));
        }
        if (source < 0 || target < 0 || !data.AsSpan(target, 12).SequenceEqual(new byte[12]))
            throw new InvalidDataException("Unexpected Unity video shader mapping.");
        data.AsSpan(source, 12).CopyTo(data.AsSpan(target, 12));
    }

    // Reuse the player's translated flip and split-alpha programs. Android's
    // decoder supplies an external texture instead of a regular 2D texture.
    static string? VideoPass(string name) => name switch
    {
        "Flip_RGBA_To_RGBA" => "RGBAExternal_To_RGBA",
        "Flip_RGBASplit_To_RGBA" => "RGBASplitExternal_To_RGBA",
        _ => null
    };

    static byte[] ExternalVideo(byte[] program)
    {
        const string header = "#ifdef FRAGMENT\n#version 300 es\n";
        const string sampler = "sampler2D _MainTex;";
        var src = Encoding.UTF8.GetString(program).Replace("\r\n", "\n");
        int fragment = src.IndexOf(header, StringComparison.Ordinal);
        if (fragment < 0 || src.IndexOf(sampler, fragment, StringComparison.Ordinal) < 0)
            throw new InvalidDataException("Unsupported Unity video texture program.");
        var body = src[(fragment + header.Length)..].Replace(sampler, "samplerExternalOES _MainTex;");
        return Encoding.UTF8.GetBytes(src[..(fragment + header.Length)] +
            "#extension GL_OES_EGL_image_external_essl3 : require\n" + body);
    }
}
