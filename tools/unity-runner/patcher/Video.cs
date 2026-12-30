using System.Text;

static partial class Gles3
{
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
