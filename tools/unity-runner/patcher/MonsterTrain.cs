using Mono.Cecil;
using Mono.Cecil.Cil;

static class MonsterTrain
{
    public static int Adapt(ModuleDefinition mod)
    {
        // The PC client registers as a provider only once desktop Steam is running. The game's
        // local save loader already uses AppManager.PlatformServices for files and directories.
        // Give the backup code that same instance if the provider notification hasn't arrived.
        var manager = mod.GetType("SaveManager");
        var load = manager?.Methods.SingleOrDefault(m => m.Name == "StartLoadingMetagame" && !m.IsStatic && m.HasBody);
        var services = manager?.Fields.SingleOrDefault(f => f.Name == "platformServices" && !f.IsStatic);
        var getter = load?.Body.Instructions.Select(i => i.Operand).OfType<MethodReference>()
            .FirstOrDefault(m => m.DeclaringType.FullName == "ShinyShoe.AppManager" && m.Name == "get_PlatformServices"
                && !m.HasThis && m.Parameters.Count == 0 && m.ReturnType.FullName == services?.FieldType.FullName);
        if (load == null || services == null || getter == null)
            throw new InvalidDataException("Monster Train's save system has changed. Use the supported Windows build.");
        var il = load.Body.GetILProcessor();
        var first = load.Body.Instructions[0];
        il.InsertBefore(first, il.Create(OpCodes.Ldarg_0));
        il.InsertBefore(first, il.Create(OpCodes.Ldfld, services));
        il.InsertBefore(first, il.Create(OpCodes.Brtrue, first));
        il.InsertBefore(first, il.Create(OpCodes.Ldarg_0));
        il.InsertBefore(first, il.Create(OpCodes.Call, getter));
        il.InsertBefore(first, il.Create(OpCodes.Stfld, services));

        // Use the game's built-in Unity decoder on a fresh profile. Existing settings
        // are still read normally and the player can change them from the settings page.
        var prefs = mod.GetType("PreferencesManager/PreferencesLocal/PreferenceLocalItems");
        var backend = prefs?.Fields.SingleOrDefault(f => f.Name == "pcVideoPlaybackBackend");
        var unity = mod.GetType("PreferencesManager/VideoPlaybackBackend")?.Fields.SingleOrDefault(f => f.Name == "Unity");
        var ctor = prefs?.Methods.SingleOrDefault(m => m.IsConstructor && !m.IsStatic && !m.HasParameters && m.HasBody);
        if (ctor == null || backend == null || unity?.Constant is not int choice ||
            backend.FieldType.FullName != unity.DeclaringType.FullName || ctor.Body.Instructions.Last().OpCode != OpCodes.Ret)
            throw new InvalidDataException("Monster Train's video settings have changed. Use the supported Windows build.");
        il = ctor.Body.GetILProcessor();
        var end = ctor.Body.Instructions.Last();
        il.InsertBefore(end, il.Create(OpCodes.Ldarg_0));
        il.InsertBefore(end, il.Create(OpCodes.Ldc_I4, choice));
        il.InsertBefore(end, il.Create(OpCodes.Stfld, backend));
        return 2;
    }
}
