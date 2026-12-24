using System.Collections.Generic;
using System.Numerics;

namespace PartyBell;

// A materia melder, the aetheryte to teleport to, the aethernet shard to take from there, or 0 to walk, and how far the walk starts from them.
internal sealed record Melder(uint Territory, Vector3 Position, uint Aetheryte, uint Hub, uint Shard, float Distance, IReadOnlySet<uint> Town);

internal sealed record MelderMap(HashSet<uint> Npcs, List<Melder> Places);
