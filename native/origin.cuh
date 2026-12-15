#pragma once
#include "core.hpp"
#include <cmath>

namespace origin {
struct Point { int x,z; };
struct Hash { U a,b; };
// Network-order MD5 halves of minecraft:{offset,continentalness,ridge,
// erosion,temperature,vegetation}, then octave_-10 through octave_-1.
__constant__ Hash keys[]={
    {0x080518cf6af25384ULL,0x3f3dfb40a54febd5ULL},
    {0x83886c9d0ae3a662ULL,0xafa638a61b42e8adULL},
    {0xefc8ef4d36102b34ULL,0x1beeeb324a0f24eaULL},
    {0xd02491e6058f6fd8ULL,0x4792512c94c17a80ULL},
    {0x5c7e6b29735f0d7fULL,0xf7d86f1bbc734988ULL},
    {0x81bb4d22e8dc168eULL,0xf1c8b4bea16303cdULL},
    {0x36d326eed40efeb2ULL,0x5be9ce18223c636aULL},
    {0x082fe255f8be6631ULL,0x4e96119e22dedc81ULL},
    {0x0ef68ec68504005eULL,0x48b6bf93a2789640ULL},
    {0xf11268128982754fULL,0x257a1d670430b0aaULL},
    {0xe51c98ce7d1de664ULL,0x5f9478a733040c45ULL},
    {0x6d7b49e7e429850aULL,0x2e3063c622a24777ULL},
    {0xbd90d5377ba1b762ULL,0xc07317d419a7548dULL},
    {0x53d39c6752dac858ULL,0xbcd1c5a80ab65b3eULL},
    {0xb4a24d7a84e7677bULL,0x023ff9668e89b5c4ULL},
    {0xdffa22b534c5f608ULL,0xb9b67517d3665ca9ULL}
};
struct Octave { int key,depth; float weight; };
// 26.3 NormalNoise.create: paired layers, normalized float amplitudes.
__constant__ Octave octaves[]={
    {0,3,.6666667f},{0,2,.33333334f},{0,1,.16666667f},
    {1,9,.7514677f},{1,8,.37573385f},{1,7,.37573385f},
    {1,6,.18786693f},{1,5,.09393346f},{1,4,.023483366f},
    {1,3,.011741683f},{1,2,.0058708414f},{1,1,.0029354207f},
    {2,7,.63492066f},{2,6,.63492066f},{2,5,.15873016f},
    {3,9,.71684587f},{3,8,.35842294f},{3,6,.089605734f},{3,5,.044802867f},
    {4,10,.95238096f},{4,8,.15873016f},{5,8,.5643739f},{5,7,.28218696f}
};
__device__ inline void fork(Sequence& r,Hash h){
    U a=r.next()^h.a,b=r.next()^h.b;
    r.a=a;r.b=b;
    if(!(a|b)){r.a=0x9e3779b97f4a7c15ULL;r.b=0x6a09e667f3bcc909ULL;}
}
__device__ inline float fade(float x){return x*x*x*(x*(x*6-15)+10);}
__device__ inline float lerp(float t,float a,float b){return a+t*(b-a);}
__device__ inline float grad(int h,float x,float y,float z){
    h&=15;
    float a=h<8?x:y,b=h<4?y:(h==12||h==14?x:z);
    return (h&1?-a:a)+(h&2?-b:b);
}
struct Layer {
    double x,y,z,frequency;
    unsigned char p[256];
    __device__ void init(U seed,int i){
        Octave o=octaves[i/2];
        Sequence r(seed);r.setWorld(seed);
        fork(r,keys[o.key]);
        if(i&1){r.next();r.next();}
        fork(r,keys[16-o.depth]);
        frequency=(i&1?1.0181268882175227:1.)/(1<<o.depth);
        x=double(r.next()>>11)*0x1p-45;
        y=double(r.next()>>11)*0x1p-45;
        z=double(r.next()>>11)*0x1p-45;
        for(int k=0;k<256;k++)p[k]=k;
        for(int k=0;k<256;k++){
            int j=k+r.pick(256-k);
            auto t=p[j];p[j]=p[k];p[k]=t;
        }
    }
    __device__ int perm(int i)const{return p[i&255];}
    __device__ float sample(double u,double v,double w)const{
        // Spawn coordinates are always within the gradient wrap interval.
        u=u*frequency+x;v=v*frequency+y;w=w*frequency+z;
        int a=int(floor(u)),b=int(floor(v)),c=int(floor(w));
        float dx=float(u-a),dy=float(v-b),dz=float(w-c);
        float tx=fade(dx),ty=fade(dy),tz=fade(dz);
        int l=perm(a)+b,r=perm(a+1)+b;
        int ll=perm(l)+c,lr=perm(r)+c,hl=perm(l+1)+c,hr=perm(r+1)+c;
        float low=lerp(ty,lerp(tx,grad(perm(ll),dx,dy,dz),grad(perm(lr),dx-1,dy,dz)),
                         lerp(tx,grad(perm(hl),dx,dy-1,dz),grad(perm(hr),dx-1,dy-1,dz)));
        float high=lerp(ty,lerp(tx,grad(perm(ll+1),dx,dy,dz-1),grad(perm(lr+1),dx-1,dy,dz-1)),
                          lerp(tx,grad(perm(hl+1),dx,dy-1,dz-1),grad(perm(hr+1),dx-1,dy-1,dz-1)));
        return lerp(tz,low,high);
    }
};
__device__ inline float stack(const Layer* layers,int start,int end,double x,double y,double z){
    float sum=0;
    for(int i=start*2;i<end*2;i++)sum+=octaves[i/2].weight*layers[i].sample(x,y,z);
    return sum;
}
__device__ inline I penalty(float value,int lo){
    int q=int(value*10000.f);
    I d=q<lo?lo-q:q>10000?q-10000:0;
    return d*d;
}
struct Shifted {double u,v;};
__device__ inline Shifted shift(const Layer* l,double x,double z){
    return {x+4*stack(l,0,3,x,0,z),z+4*stack(l,0,3,z,x,0)};
}
__device__ inline I fitness(const Layer* l,Point p){
    auto [u,v]=shift(l,p.x>>2,p.z>>2);
    I d=penalty(stack(l,3,12,u,0,v),-1100)
       +penalty(fabsf(stack(l,12,15,u,0,v)),1600)
       +penalty(stack(l,15,19,u,0,v),-10000)
       +penalty(stack(l,19,21,u,0,v),-10000)
       +penalty(stack(l,21,23,u,0,v),-10000);
    return d*4194304+I(p.x)*p.x+I(p.z)*p.z;
}
// Float angle accumulation and double trig, fixed center per pass.
inline int ring(Point* points,int limit,int step){
    int n=0;
    for(int r=step;r<=limit;r+=step)
        for(float a=0;a<=6.283185307179586;a+=float(step)/r)
            points[n++]={int(std::sin(double(a))*r),int(std::cos(double(a))*r)};
    return n;
}
__constant__ Point offsets[1024];
__global__ void find(Origin* jobs,int coarse,int total){
    __shared__ Layer layers[46];
    __shared__ I scores[128];
    __shared__ int indices[128];
    __shared__ Point center;
    int t=threadIdx.x;
    if(t<46)layers[t].init(jobs[blockIdx.x].seed,t);
    if(!t)center={0,0};
    __syncthreads();
    for(int pass=0;pass<2;pass++){
        int first=pass?coarse:0,last=pass?total:coarse;
        I best=INT64_MAX;int winner=INT32_MAX;
        for(int i=first+t;i<last;i+=128){
            Point d=offsets[i];
            I score=fitness(layers,{center.x+d.x,center.z+d.z});
            if(score<best){best=score;winner=i;}
        }
        scores[t]=best;indices[t]=winner;
        __syncthreads();
        for(int k=64;k;k/=2){
            if(t<k&&(scores[t+k]<scores[t]||(scores[t+k]==scores[t]&&indices[t+k]<indices[t]))){
                scores[t]=scores[t+k];indices[t]=indices[t+k];
            }
            __syncthreads();
        }
        if(!t){Point d=offsets[indices[0]];center.x+=d.x;center.z+=d.z;}
        __syncthreads();
    }
    if(!t){jobs[blockIdx.x].x=center.x>>4;jobs[blockIdx.x].z=center.z>>4;}
}
inline void launch(Origin* jobs,int n){
    Point points[1024]{};
    int coarse=1+ring(points+1,2048,512);
    int total=coarse+1+ring(points+coarse+1,512,32);
    ck(cudaMemcpyToSymbol(offsets,points,total*sizeof(Point)));
    find<<<n,128>>>(jobs,coarse,total);
    ck(cudaGetLastError());
}
}
