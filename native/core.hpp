#pragma once
#include <cstdint>
#ifdef __CUDACC__
#define HD __host__ __device__ inline
#else
#define HD inline
#endif
using U=uint64_t;
using I=int64_t;
using W=uint32_t;

// Java Random's two signed int additions must be sign extended for nextLong.
struct Legacy {
    U s;
    HD explicit Legacy(U seed):s((seed^0x5deece66dULL)&0xffffffffffffULL){}
    HD W bits(int n){s=(s*0x5deece66dULL+11)&0xffffffffffffULL;return W(s>>(48-n));}
    HD U nextLong(){U hi=bits(32);return (hi<<32)+U(int32_t(bits(32)));}
    HD W pick(W b){
        if(!(b&(b-1)))return W((U(b)*bits(31))>>31);
        for(;;){W v=bits(31),r=v%b;if(v-r+b-1<0x80000000u)return r;}
    }
};
HD U salted(U seed,int x,int z,int salt){return seed+341873128712ULL*x+132897987541ULL*z+salt;}
HD bool treasure(U seed,int x,int z){
    return Legacy(salted(seed,x,z,10387320)).bits(24)<167773u; // nextFloat() < .01f
}
struct Candidate {int x,z,roll;};
HD Candidate nether(U seed,int rx,int rz){
    Legacy r(salted(seed,rx,rz,30084232));
    int x=rx*27+int(r.pick(23)), z=rz*27+int(r.pick(23));
    Legacy base(seed);
    U a=base.nextLong(),b=base.nextLong();
    Legacy choice(seed^(a*x)^(b*z));
    return {x,z,int(choice.pick(5))}; // selection order only, biome fallback is possible
}
HD U mix(U v){
    v=(v^(v>>30))*0xbf58476d1ce4e5b9ULL;
    v=(v^(v>>27))*0x94d049bb133111ebULL;
    return v^(v>>31);
}
HD U rot(U x,int n){return (x<<n)|(x>>(64-n));}
struct Sequence {
    U a,b; W calls=0;
    HD explicit Sequence(U seed){
        U l=seed^0x6a09e667f3bcc909ULL;
        // MD5 of the fully qualified random_sequence key, in network byte order
        a=mix(l^0xf79b444cdb83b923ULL);
        b=mix((l+0x9e3779b97f4a7c15ULL)^0xe09fad0dcb68166aULL);
        if(!(a|b)){a=0x9e3779b97f4a7c15ULL;b=0x6a09e667f3bcc909ULL;}
    }
    HD void setWorld(U seed){
        U l=seed^0x6a09e667f3bcc909ULL;
        a=mix(l);b=mix(l+0x9e3779b97f4a7c15ULL);
    }
    HD U worldLong(){
        U hi=next()&0xffffffff00000000ULL;
        return hi+U(int32_t(next()>>32));
    }
    HD U next(){
        ++calls; U v=rot(a+b,17)+a;
        b^=a; a=rot(a,49)^b^(b<<21); b=rot(b,28);
        return v;
    }
    HD W pick(W n){
        for(;;){U p=U(W(next()))*n;if(W(p)>=W(-n)%n)return W(p>>32);}
    }
    // Table entry in high byte, exact stack count in low byte.
    HD W trade(){
        W r=pick(469);
        if(r<13){pick(1);pick(3);return (r<5?0:256)+1;}
        if(r<39)return ((r<21?2:r<29?3:4)<<8)+1;
        if(r<49)return (5<<8)+10+pick(27);
        if(r<59)return (6<<8)+2+pick(3);
        if(r<69)return (7<<8)+1;
        if(r<89)return (8<<8)+3+pick(7);
        if(r<109)return (9<<8)+5+pick(8);
        if(r<149)return (10<<8)+1;
        if(r<189)return (11<<8)+1+pick(3);
        if(r<229)return (12<<8)+1;
        if(r<269)return (13<<8)+2+pick(3);
        if(r<349)return ((r<309?14:15)<<8)+2+pick(7);
        if(r<389)return (16<<8)+6+pick(7);
        return ((r<429?17:18)<<8)+8+pick(9);
    }
};
struct Chest {U rng;int iron,gold,tnt;};
HD Chest chest(U seed,int x,int z,int salt){
    Sequence s(seed);s.setWorld(seed);
    U a=s.worldLong()|1,b=s.worldLong()|1;
    s.setWorld(((a*x+b*z)^seed)+salt);
    Chest c{s.worldLong(),0,0,0};
    Legacy loot(c.rng);
    int n=5+loot.pick(4);
    for(int i=0;i<n;i++){
        int r=loot.pick(35);
        if(r<20)c.iron+=1+loot.pick(4);
        else if(r<30)c.gold+=1+loot.pick(4);
        else c.tnt+=1+loot.pick(2);
    }
    return c;
}
struct Draw {W item,calls;U a,b;};
struct TestVector {U legacy,mask; Candidate region[9];};
HD TestVector placement(U seed,int x,int z){
    TestVector t{};t.legacy=Legacy(seed).nextLong();
    for(int k=0;k<64;k++)t.mask|=U(treasure(seed,x+(k%8)-4,z+(k/8)-4))<<k;
    for(int k=0;k<9;k++)t.region[k]=nether(seed,x+k%3-1,z+k/3-1);
    return t;
}
HD W testFilter(U seed,int kind,int cap){
    if(kind==0){
        W n=0;for(int k=0;k<25;k++)n+=treasure(seed,k%5-2,k/5-2);
        return n;
    }
    if(kind==1){
        W n=0;for(int k=0;k<4;k++){auto c=nether(seed,k%2-1,k/2-1);n+=c.roll>=2 && c.x*c.x+c.z*c.z<=100;}
        return n;
    }
    Sequence s(seed);W pearls=0;
    for(int k=0;k<cap;k++){W v=s.trade();if((v>>8)==6)pearls+=v&255;}
    return pearls>=16;
}
