#include "core.hpp"
#include <fstream>
#include <iostream>
int main(int argc,char**argv){
    if(argc!=2)return 1;
    I seed,rng;int x,y,z,i,g,t,n=0,salt=30000;
    std::ifstream f(argv[1]);
    while(f>>seed>>x>>y>>z>>rng>>i>>g>>t){
        auto c=chest(seed,x-9,z-9,salt);
        if(c.rng!=U(rng)||i!=c.iron||g!=c.gold||t!=c.tnt||!treasure(seed,(x-9)/16,(z-9)/16)){
            std::cerr<<"mismatch "<<seed<<" salt "<<salt<<" "<<I(c.rng)<<" "<<c.iron<<" "<<c.gold<<" "<<c.tnt<<"\n";return 1;
        }
        n++;
    }
    std::cout<<"verified "<<n<<" generated chests, salt "<<salt<<"\n";
    return n?0:1;
}
