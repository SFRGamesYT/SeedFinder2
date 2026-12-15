#pragma once
#include "core.hpp"

namespace spawn {
// Normal 26.3 Overworld. Block predicates are packed bottom up, omitting
// air above the column. A full face means Block.isFaceFull(shape, UP).
constexpr int minY=-64, maxY=319, chunks=121;
enum BlockFlag { NonAir=1, MaterialMotion=2, Fluid=4, FullFace=8 };
struct Column { W offset,length; };
struct Job { I seed; int cx,cz,fallbackY,first,count; };
struct Result { int x,y,z,step; }; // -1: need more terrain; 121: fallback
struct Spiral {
    int x=0,z=0,dx=0,dz=-1;
    HD void advance(){
        if(x==z||(x<0&&x==-z)||(x>0&&x==1-z)){
            int t=dx;dx=-dz;dz=t;
        }
        x+=dx;z+=dz;
    }
};
HD int landing(Column c,const char* flags){
    const char* blocks=flags+c.offset;
    int surface=-1,motion=-1,floor=-1;
    for(int i=int(c.length)-1;i>=0;--i){
        int f=blocks[i];
        if(surface<0&&(f&NonAir))surface=i;
        if(motion<0&&(f&(MaterialMotion|Fluid)))motion=i;
        if(f&MaterialMotion){floor=i;break;}
    }
    if(motion<0||(surface<=motion&&surface>floor))return minY;
    int start=motion+1<int(c.length)?motion+1:motion;
    for(int i=start;i>=0;--i){
        int f=blocks[i];
        if(f&Fluid)break;
        if(f&FullFace)return minY+i+1;
    }
    return minY; // lowest possible landing is minY+1
}
HD Result select(Job j,const Column* columns,const char* flags,int lane){
    Spiral s;
    for(int step=0;step<j.count;step++,s.advance()){
        // X outer, Z inner. Test 32 columns at once, always choose the
        // earliest valid column, independent of lane completion order.
        for(int base=0;base<256;){
            int index=base+lane;
            int y=landing(columns[j.first+step*256+index],flags);
#ifdef __CUDA_ARCH__
            W mask=__ballot_sync(0xffffffffu,y!=minY);
            if(!mask){base+=32;continue;}
            int winner=__ffs(mask)-1;
            index=base+winner;
            y=__shfl_sync(0xffffffffu,y,winner);
#else
            if(y==minY){++base;continue;}
#endif
            return {(j.cx+s.x)*16+index/16,y,(j.cz+s.z)*16+index%16,step};
        }
    }
    if(j.count<chunks)return {0,0,0,-1};
    return {j.cx*16+8,j.fallbackY,j.cz*16+8,chunks};
}
struct Hit { int x,z; Chest loot; };
HD int floor16(int x){return x/16-(x%16<0);}
HD Hit attempt(I seed,Result p,int radius,int reach,int k){
    int x=floor16(p.x)+k%(2*reach+1)-reach;
    int z=floor16(p.z)+k/(2*reach+1)-reach;
    int dx=x*16+9-p.x,dz=z*16+9-p.z;
    if(dx*dx+dz*dz>radius*radius||!treasure(U(seed),x,z))return {};
    return {x*16+9,z*16+9,chest(U(seed),x*16,z*16,30000)};
}
#ifdef __CUDACC__
__global__ void kernel(const Job* jobs,int n,const Column* columns,const char* flags,
                       int radius,int reach,int cells,Result* results,Hit* hits){
    int i=(blockIdx.x*blockDim.x+threadIdx.x)/32,lane=threadIdx.x%32;
    if(i>=n)return;
    Job j=jobs[i];
    auto p=select(j,columns,flags,lane);
    if(!lane)results[i]=p;
    if(p.step<0)return;
    for(int k=lane;k<cells;k+=32)hits[i*cells+k]=attempt(j.seed,p,radius,reach,k);
}
#endif
}
