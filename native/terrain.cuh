#pragma once
#include "origin.cuh"

// Pinned 26.3 normal Overworld, new chunks without old-world blending.
// This is a density-function stage. It cannot identify a standable block.
namespace terrain {
struct Node { int axis,first,count; };
struct Knot { float x,derivative,value; int child; };
#include "../build/terrain-tables.cuh"

// CubicSpline.Multipoint.sample. Keep Java's float operation order, including
// the two separate lerps and the endpoint linear extrapolation.
template<int depth>
__device__ float sample(int id,const float* coords){
    Node node=nodes[id];
    float x=coords[node.axis];
    int i=node.first,last=i+node.count-1;
    while(i<last&&x>=knots[i+1].x)++i;
    Knot a=knots[i];
    float left=a.value;
    if constexpr(depth>1)if(a.child>=0)left=sample<depth-1>(a.child,coords);
    if(i==last||x<a.x)return a.derivative==0?left:left+a.derivative*(x-a.x);
    Knot b=knots[i+1];
    float right=b.value;
    if constexpr(depth>1)if(b.child>=0)right=sample<depth-1>(b.child,coords);
    float span=b.x-a.x,t=(x-a.x)/span;
    float p=a.derivative*span-(right-left),q=-b.derivative*span+(right-left);
    return origin::lerp(t,left,right)+t*(1-t)*origin::lerp(t,p,q);
}

// preliminary_surface_level feeds the aquifer and surface rules. Scan the
// same eight-block cells and test density strictly above zero, even below Y=0.
__device__ int preliminary(float offset,float factor){
    float upper=fminf(320.f,fmaxf(-40.f,(.2734375f/factor-offset)*-128.f+128.f));
    for(int y=int(floorf(upper/8))*8;y>=-64;y-=8){
        float depth=1.5f-(y+64)*.0078125f+offset;
        float d=depth*factor;
        d=fminf(64.f,fmaxf(-64.f,(d<0?d*.25f:d)*4-.703125f));
        float top=1.f-min(16,max(0,y-240))*.0625f;
        float bottom=min(24,y+64)*(1.f/24.f);
        d=origin::lerp(bottom,.1171875f,origin::lerp(top,-.078125f,d));
        if(d-.390625f>0)return y;
    }
    return -64;
}
struct Fields { float offset,factor,jaggedness; int surface; };
__device__ Fields column(const origin::Layer* layers,int x,int z){
    // Unlike climate-at-quart sampling, retain sub-quart block coordinates.
    auto [u,v]=origin::shift(layers,x*.25,z*.25);
    float ridge=origin::stack(layers,12,15,u,0,v);
    float axes[]={origin::stack(layers,3,12,u,0,v),origin::stack(layers,15,19,u,0,v),
        ridge,(fabsf(fabsf(ridge)-.6666667f)-.33333334f)*-3.f};
    float offset=offsetBase+sample<splineDepth>(offsetRoot,axes);
    float factor=sample<splineDepth>(factorRoot,axes);
    return {offset,factor,sample<splineDepth>(jaggednessRoot,axes),preliminary(offset,factor)};
}
struct Tile { I seed; int x,z; };
__global__ void kernel(const Tile* jobs,Fields* out){
    __shared__ origin::Layer layers[38];
    Tile job=jobs[blockIdx.x];
    int t=threadIdx.x;
    if(t<38)layers[t].init(U(job.seed),t);
    __syncthreads();
    out[blockIdx.x*256+t]=column(layers,job.x+t/16,job.z+t%16);
}

// Diagnostic interface. Output raw binary32 bits to catch single-ULP errors.
inline int bits(float value){int out;std::memcpy(&out,&value,sizeof(out));return out;}
inline void tiles(){
    std::vector<Tile> jobs;
    while(std::cin>>std::ws&&!std::cin.eof()){
        Tile job{};
        if(!(std::cin>>job.seed>>job.x>>job.z)||jobs.size()>=1024||
           job.x< -30000000||job.x>29999984||job.z< -30000000||job.z>29999984)
            throw std::runtime_error("invalid surface tile");
        jobs.push_back(job);
    }
    if(jobs.empty())throw std::runtime_error("empty surface batch");
    Buffer<Tile> in(jobs.size());
    Buffer<Fields> out(jobs.size()*256);
    ck(cudaMemcpy(in.p,jobs.data(),in.bytes,cudaMemcpyHostToDevice));
    kernel<<<unsigned(jobs.size()),256>>>(in.p,out.p);
    ck(cudaGetLastError());
    std::vector<Fields> rows(jobs.size()*256);
    out.read(rows.data());
    for(auto f:rows)std::cout<<bits(f.offset)<<' '<<bits(f.factor)<<' '<<bits(f.jaggedness)<<' '<<f.surface<<'\n';
}
}
