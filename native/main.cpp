#include "core.hpp"
#include "spawn.hpp"
#include <vector>
#include <string>
#include <fstream>
#include <iostream>
#include <chrono>
#include <stdexcept>
#include <algorithm>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <thread>
#ifdef __CUDACC__
#include <cuda_runtime.h>
void ck(cudaError_t e){if(e!=cudaSuccess)throw std::runtime_error(cudaGetErrorString(e));}
template<class T> struct Buffer {
    T *p; size_t bytes;
    explicit Buffer(size_t n):bytes(n*sizeof(T)){ck(cudaMalloc(&p,bytes));}
    void read(T *out){ck(cudaMemcpy(out,p,bytes,cudaMemcpyDeviceToHost));}
    ~Buffer(){cudaFree(p);}
};
__global__ void traceKernel(const I* seeds,int n,int m,TestVector* v,Draw* d){
    int i=blockIdx.x*blockDim.x+threadIdx.x;if(i>=n)return;
    U seed=seeds[i];v[i]=placement(seed,int(seed%257)-128,int((seed>>32)%257)-128);
    Sequence s(seed);
    for(int j=0;j<m;j++){W t=s.trade();d[j*n+i]={t,s.calls,s.a,s.b};}
}
__global__ void filterKernel(U start,int n,int kind,int cap,W *out){
    int i=blockIdx.x*blockDim.x+threadIdx.x;
    if(i<n)out[i]=testFilter(start+i,kind,cap);
}
#endif
using namespace std;
using Clock=chrono::steady_clock;
static void spawnScan(int radius){
    if(radius<1||radius>256)throw runtime_error("spawn radius");
    vector<spawn::Job> jobs;
    vector<spawn::Column> columns;
    vector<char> flags;
    while(cin>>ws&&!cin.eof()){
        spawn::Job j{};
        if(!(cin>>j.seed>>j.cx>>j.cz>>j.fallbackY>>j.count)||
           j.cx < -1875000||j.cx>1875000||j.cz < -1875000||j.cz>1875000||
           j.count<1||j.count>spawn::chunks||jobs.size()>=4096||
           columns.size()+256*j.count>4194304)throw runtime_error("spawn job or batch size");
        j.first=int(columns.size());
        for(int k=0;k<256*j.count;k++){
            spawn::Column c{};
            string f;
            if(!(cin>>f)||f.size()>spawn::maxY-spawn::minY+1)throw runtime_error("invalid spawn column");
            c.offset=W(flags.size());
            c.length=W(f.size());
            for(char ch:f){
                int bits=ch>='0'&&ch<='9'?ch-'0':ch>='a'&&ch<='f'?ch-'a'+10:-1;
                if(bits<0||(bits&&!(bits&spawn::NonAir)))throw runtime_error("invalid block flags");
                flags.push_back(char(bits));
            }
            columns.push_back(c);
        }
        jobs.push_back(j);
    }
    int n=int(jobs.size()),reach=(radius+15)/16,cells=(2*reach+1)*(2*reach+1);
    if(!n)throw runtime_error("empty spawn batch");
    vector<spawn::Result> results(n);
    vector<spawn::Hit> hits(n*cells);
#ifdef __CUDACC__
    Buffer<spawn::Job> j(n);Buffer<spawn::Column> c(columns.size());Buffer<char> f(flags.size());
    Buffer<spawn::Result> r(n);Buffer<spawn::Hit> h(n*cells);
    ck(cudaMemcpy(j.p,jobs.data(),j.bytes,cudaMemcpyHostToDevice));
    ck(cudaMemcpy(c.p,columns.data(),c.bytes,cudaMemcpyHostToDevice));
    ck(cudaMemcpy(f.p,flags.data(),f.bytes,cudaMemcpyHostToDevice));
    spawn::kernel<<<(n+3)/4,128>>>(j.p,n,c.p,f.p,radius,reach,cells,r.p,h.p);
    ck(cudaGetLastError());r.read(results.data());h.read(hits.data());
#else
    for(int i=0;i<n;i++){
        auto p=results[i]=spawn::select(jobs[i],columns.data(),flags.data(),0);
        if(p.step>=0)for(int k=0;k<cells;k++)hits[i*cells+k]=spawn::attempt(jobs[i].seed,p,radius,reach,k);
    }
#endif
    for(int i=0;i<n;i++){
        auto p=results[i];cout<<jobs[i].seed<<' ';
        if(p.step<0){cout<<"need-terrain\n";continue;}
        cout<<p.x<<' '<<p.y<<' '<<p.z<<' '<<p.step;
        for(int k=0;k<cells;k++){
            auto h=hits[i*cells+k];
            // Treasure chest X is congruent to 9 mod 16, so zero is a safe
            // sentinel even for chunk x=0.
            if(h.x)cout<<' '<<h.x<<' '<<h.z<<' '<<I(h.loot.rng)<<' '<<h.loot.iron<<' '<<h.loot.gold<<' '<<h.loot.tnt;
        }
        cout<<'\n';
    }
}
struct ChestInput { I seed; int x,z; };
#ifdef __CUDACC__
__global__ void chestKernel(const ChestInput* in,int n,Chest* out){
    int i=blockIdx.x*blockDim.x+threadIdx.x;
    if(i<n)out[i]=chest(U(in[i].seed),in[i].x,in[i].z,30000);
}
#endif
static void chests(){
    vector<ChestInput> in;ChestInput c;
    while(cin>>c.seed>>c.x>>c.z)in.push_back(c);
    int n=int(in.size());
    if(n<1||n>65536)throw runtime_error("chest batch size");
    vector<Chest> out(n);
#ifdef __CUDACC__
    Buffer<ChestInput> a(n);Buffer<Chest> b(n);
    ck(cudaMemcpy(a.p,in.data(),a.bytes,cudaMemcpyHostToDevice));
    chestKernel<<<(n+255)/256,256>>>(a.p,n,b.p);
    ck(cudaGetLastError());b.read(out.data());
#else
    for(int i=0;i<n;i++)out[i]=chest(U(in[i].seed),in[i].x,in[i].z,30000);
#endif
    for(int i=0;i<n;i++)cout<<in[i].seed<<' '<<I(out[i].rng)<<' '<<out[i].iron<<' '<<out[i].gold<<' '<<out[i].tnt<<'\n';
}
template<typename F> static void parallel(int n,F fn){
    auto p=getenv("SF_THREADS");
    int count=min(n,max(1,min(64,p?atoi(p):8)));
    vector<thread> workers;
    for(int k=1;k<count;k++) workers.emplace_back([&,k](){
        for(int i=n*k/count;i<n*(k+1)/count;i++)fn(i);
    });
    for(int i=0;i<n/count;i++)fn(i);
    for(auto& w:workers)w.join();
}
struct Origin { I seed;int x,z; };
#ifdef __CUDACC__
#include "origin.cuh"
#include "terrain.cuh"
#endif
// The server tries an 11x11 spiral of chunks about its noise-derived origin.
// Every block in those chunks plus the full fallback is allowed here.
HD W windowCell(Origin a,int k,int reach,int radius){
    int u=k%(2*reach+1)-reach,v=k/(2*reach+1)-reach;
    int x=a.x+u,z=a.z+v;
    if(!treasure(a.seed,x,z))return 0;
    int dx=u*16+9,dz=v*16+9;
    dx=dx< -80?-80-dx:dx>95?dx-95:0;
    dz=dz< -80?-80-dz:dz>95?dz-95:0;
    if(dx*dx+dz*dz>radius*radius)return 0;
    auto c=chest(a.seed,x*16,z*16,30000);
    return c.rng==0||c.iron>=7?2:1;
}
#ifdef __CUDACC__
__global__ void windowKernel(Origin* a,int n,int cells,int reach,int radius,W* out){
    int i=blockIdx.x*blockDim.x+threadIdx.x;
    if(i<n*cells)out[i]=windowCell(a[i/cells],i%cells,reach,radius);
}
#endif
static void window(int radius,bool seeded=false){
    if(radius<1||radius>256)throw runtime_error("radius");
    vector<Origin> origins; Origin p;
    if(seeded){while(cin>>p.seed)origins.push_back({p.seed,0,0});}
    else while(cin>>p.seed>>p.x>>p.z)origins.push_back(p);
    int n=int(origins.size()),reach=6+(radius+15)/16,dim=2*reach+1,cells=dim*dim;
    if(n<1||n>16384)throw runtime_error("window batch size");
    vector<W> out(n*cells);
#ifdef __CUDACC__
    Buffer<Origin> a(n);Buffer<W> b(n*cells);
    ck(cudaMemcpy(a.p,origins.data(),a.bytes,cudaMemcpyHostToDevice));
    if(seeded)origin::launch(a.p,n);
    windowKernel<<<(n*cells+255)/256,256>>>(a.p,n,cells,reach,radius,b.p);
    ck(cudaGetLastError());b.read(out.data());
    if(seeded)a.read(origins.data());
#else
    parallel(n,[&](int i){for(int j=0;j<cells;j++)out[i*cells+j]=windowCell(origins[i],j,reach,radius);});
#endif
    for(int i=0;i<n;i++){
        cout<<origins[i].seed;
        if(seeded)cout<<' '<<origins[i].x<<' '<<origins[i].z;
        for(int j=0;j<cells;j++)if(out[i*cells+j])
            cout<<' '<<origins[i].x+j%dim-reach<<' '<<origins[i].z+j/dim-reach<<' '<<out[i*cells+j];
        cout<<'\n';
    }
}
static void trace(const string& path,int m){
    ifstream in(path);if(!in)throw runtime_error("input");
    vector<I> seeds;string line;
    while(getline(in,line)){if(line.empty())continue;size_t j;I seed=stoll(line,&j);if(j!=line.size())throw runtime_error("bad seed");seeds.push_back(seed);}
    int n=int(seeds.size());if(!n||n>65536||m<1||m>4096||U(n)*m>16000000)throw runtime_error("trace size");
    vector<TestVector> v(n);vector<Draw>d(n*m);
#ifdef __CUDACC__
    Buffer<I> ids(n);Buffer<TestVector> vv(n);Buffer<Draw> dd(n*m);
    ck(cudaMemcpy(ids.p,seeds.data(),ids.bytes,cudaMemcpyHostToDevice));
    traceKernel<<<(n+127)/128,128>>>(ids.p,n,m,vv.p,dd.p);
    ck(cudaGetLastError());vv.read(v.data());dd.read(d.data());
#else
    for(int i=0;i<n;i++){
        U seed=seeds[i];v[i]=placement(seed,int(seed%257)-128,int((seed>>32)%257)-128);
        Sequence s(seed);
        for(int j=0;j<m;j++){W t=s.trade();d[j*n+i]={t,s.calls,s.a,s.b};}
    }
#endif
    for(int i=0;i<n;i++){
        auto& t=v[i];cout<<seeds[i]<<' '<<I(t.legacy)<<' '<<I(t.mask);
        for(auto c:t.region)cout<<' '<<c.x<<' '<<c.z<<' '<<c.roll;
        cout<<'\n';
        for(int j=0;j<m;j++){
            auto r=d[j*n+i]; cout<<j+1<<' '<<(r.item>>8)<<' '<<(r.item&255)<<' '<<r.calls<<' '<<I(r.a)<<' '<<I(r.b)<<'\n';
        }
    }
}
static void batch(I start,int n,int kind,int cap,int reps,bool list){
    if(n<1||n>16777216||cap<1||cap>100000||start>INT64_MAX-(n-1))throw runtime_error("range");
    vector<W> out(n);
#ifdef __CUDACC__
    Buffer<W> buf(n);
#endif
    for(int r=0;r<reps;r++){
        auto t=Clock::now();
#ifdef __CUDACC__
        filterKernel<<<(n+255)/256,256>>>(U(start),n,kind,cap,buf.p);
        ck(cudaGetLastError());buf.read(out.data());
#else
        parallel(n,[&](int i){out[i]=testFilter(U(start)+i,kind,cap);});
#endif
        double elapsed=chrono::duration<double>(Clock::now()-t).count();
        if(list){for(int i=0;i<n;i++)if(out[i])cout<<start+i<<'\n';}
        else {
            int yes=int(count_if(out.begin(),out.end(),[](W x){return x>0;}));
            printf("%d,%d,%lld,%d,%d,%d,%.9f,%.0f\n",kind,cap,(long long)start,n,r,yes,elapsed,n/elapsed);
        }
    }
}
int main(int argc,char** argv){
    try{
        ios::sync_with_stdio(false);
        if(argc==3&&string(argv[1])=="spawn")spawnScan(stoi(argv[2]));
        else if(argc==2&&string(argv[1])=="chests")chests();
        else if(argc==3&&string(argv[1])=="window")window(stoi(argv[2]));
#ifdef __CUDACC__
        else if(argc==3&&string(argv[1])=="seed-window")window(stoi(argv[2]),true);
        else if(argc==2&&string(argv[1])=="surface")terrain::tiles();
#endif
        else if(argc==4&&string(argv[1])=="trace")trace(argv[2],stoi(argv[3]));
        else if(argc==5&&string(argv[1])=="cap")batch(stoll(argv[2]),stoi(argv[3]),2,stoi(argv[4]),1,true);
        else if(argc==4&&string(argv[1])=="bench"){
            for(int k=0;k<4;k++)batch(stoll(argv[2]),stoi(argv[3]),min(k,2),k==3?256:72,6,false);
        }else throw runtime_error("spawn radius | window radius | seed-window radius (GPU) | surface (GPU) | chests | trace file trades | bench first count | cap first count trades");
        return 0;
    }catch(const exception& e){cerr<<e.what()<<'\n';return 1;}
}
