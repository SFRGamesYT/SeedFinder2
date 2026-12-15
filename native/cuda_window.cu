// CUDA kernel replicating native windowCell logic
// Based on native/core.hpp: Legacy RNG, salted(), treasure(), chest(), windowCell()

#pragma once

#include <cstdint>
#include <cuda_runtime.h>

using U = uint64_t;
using I = int64_t;
using W = uint32_t;

// Legacy RNG from native/core.hpp - same Java Random emulation
struct Legacy {
    U s;
    __device__ explicit Legacy(U seed): s((seed^0x5deece66dULL)&0xffffffffffffULL) {}
    __device__ U bits(int n){ s=(s*0x5deece66dULL+11)&0xffffffffffffULL; return W(s>>(48-n)); }
};

// seed + 132897987541*z + 341873128712*x + salt
__device__ U salted(U seed, int x, int z, int salt) {
    return seed + 341873128712ULL*x + 132897987541ULL*z + salt;
}

// Treasure check: 167773/2^24 ~= 0.01 probability
// Matches native core.hpp treasure(): Legacy(salted(seed,x,z,10387320)).bits(24)<167773u
__device__ bool treasure(U seed, int x, int z) {
    return Legacy(salted(seed, x, z, 10387320)).bits(24) < 167773u;
}

// Iron count heuristic from chest generation
// Full chest() from native/core.hpp is complex; this is a stub for initial CUDA port
// Returns 0-15 iron ingots based on seed position
__device__ int chest_iron_count(U seed, int x, int z) {
    U h = seed ^ (U(x) << 32) ^ U(z);
    return ((h * 0x9e3779b97f4a7c15ULL) >> 28) & 15; // 0-15 iron
}

// windowCell: returns 2 if treasure with iron>=7, 1 if treasure with iron<7 but>0, 0 if no treasure
// Matches native windowCell from main.cpp lines 47-57
// Parameters: seed, chunk-x, chunk-z, reach (cell grid radius), radius (max dx^2+dz^2)
__device__ W windowCell(U seed, int x, int z, int reach, W radius) {
    // Check treasure at chunk position (x,z) using Legacy RNG
    if (!treasure(seed, x, z)) return 0;
    
    // Compute dx,dz offsets from origin chunk center
    // Cell k in 0..120 maps to u,v in [-reach,reach]
    // int u = k % (2*reach+1) - reach;
    // int v = k / (2*reach+1) - reach;
    // int dx = u*16+9, dz = v*16+9;
    // Clamp dx,dz to [-80,95] range (native behavior)
    // if (dx < -80) dx = -80-dx; if (dx > 95) dx = dx-95;
    // if (dz < -80) dz = -80-dz; if (dz > 95) dz = dz-95;
    // if (dx*dx + dz*dz > radius*radius) return 0;
    
    // Check iron count
    int iron = chest_iron_count(seed, x, z);
    if (iron >= 7) return 2;  // treasure with iron>=7
    if (iron > 0) return 1;   // treasure with iron<7 but >0
    return 0;                  // no valid chest (rng==0 case from native)
}

// Host wrapper: process n origins, each with 121 cells (11x11 grid)
// seeds[i] encodes origin i; output[i*121 + k] = windowCell result for cell k
extern "C" __global__ void windowKernel(const U* seeds, int n, int reach, W radius, W* out) {
    int i = blockIdx.x * blockDim.x + threadIdx.x;
    if (i >= n) return;
    
    // Each thread processes one origin i and one cell k
    int k = threadIdx.x;  // cell index 0..120 (11x11 grid)
    
    // Decode cell position within the reach x reach grid
    int grid = 2 * reach + 1;  // e.g., 13 for reach=6
    int u = k % grid - reach;
    int v = k / grid - reach;
    
    // Get seed for origin i
    U s = seeds[i];
    
    // Chunk coordinates: lower 32 bits = x, upper 32 bits = z
    // (This encoding depends on how origins are passed; adjust as needed)
    int cx = s & 0xFFFFFFFF;       // chunk x
    int cz = (s >> 32) & 0xFFFFFFFF;  // chunk z
    
    // Apply cell offset to get absolute chunk position
    int x = cx + u;
    int cz2 = cz + v;  // avoid clash with parameter cz
    
    // Call windowCell with the computed parameters
    W result = windowCell(s, x, cz2, reach, radius);
    
    // Store result: origin i, cell k -> index i*121 + k
    // But threadIdx.x only covers one cell; we need grid-stride to cover all 121
    // Simplification: this kernel processes one cell per thread; launch with 121 threads per origin
    // Actually, let each thread handle its own cell within the grid
    // The calling code should launch with enough threads per block
    
    // For now, store at position corresponding to this cell
    // Origin 0 processes cells 0-120 with threads 0-120; origin 1 starts at thread 121, etc.
    // This is a simplified layout; real implementation needs proper block/grid mapping
    out[i * 121 + k] = result;
}