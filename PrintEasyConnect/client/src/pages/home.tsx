import { useState } from "react";
import { Link } from "wouter";
import { useQuery } from "@tanstack/react-query";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardFooter, CardHeader } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { MapPin, Search, Star, Clock, ArrowRight, Printer, Loader2 } from "lucide-react";
import { motion } from "framer-motion";
import mapBg from "@assets/generated_images/abstract_light_map_background_for_location_finding.png";
import heroImg from "@assets/generated_images/modern_printing_service_concept_with_documents_and_digital_devices.png";

interface Shop {
  id: string;
  name: string;
  location: string;
  latitude: string;
  longitude: string;
  priceColor: string;
  priceBW: string;
  rating: string;
  status: string;
  imageUrl: string | null;
  services: any;
  rushMultipliers: any;
  deliveryBaseRate: string;
}

function calculateDistance(lat: string, lng: string): number {
  return (Math.random() * 5).toFixed(1) as any;
}

export default function Home() {
  const [searchQuery, setSearchQuery] = useState("");
  const [viewMode, setViewMode] = useState<"list" | "map">("list");

  const { data: shops = [], isLoading } = useQuery<Shop[]>({
    queryKey: ["/api/shops"],
  });

  const filteredShops = shops.filter((shop) =>
    shop.name.toLowerCase().includes(searchQuery.toLowerCase()) ||
    shop.location.toLowerCase().includes(searchQuery.toLowerCase())
  );

  const sortedShops = [...filteredShops].sort((a, b) => {
    if (a.status === "active" && b.status !== "active") return -1;
    if (a.status !== "active" && b.status === "active") return 1;
    return 0;
  });

  return (
    <div className="space-y-8">
      {/* Hero Section */}
      <section className="relative rounded-3xl overflow-hidden bg-primary/5 text-foreground">
        <div className="grid md:grid-cols-2 items-center gap-8 p-8 md:p-12">
          <div className="space-y-6 z-10">
            <h1 className="text-4xl md:text-5xl font-display font-bold leading-tight">
              Print from <span className="text-primary">anywhere</span>, collect anytime.
            </h1>
            <p className="text-lg text-muted-foreground max-w-md">
              Connect with local printing shops, upload documents, and skip the queue. 
            </p>
            
            <div className="relative max-w-md">
              <Search className="absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground w-5 h-5" />
              <Input 
                placeholder="Find a printing shop nearby..." 
                className="pl-10 py-6 text-base bg-white shadow-sm border-transparent focus-visible:ring-primary"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
              />
            </div>
          </div>
          <div className="relative h-64 md:h-96 rounded-2xl overflow-hidden shadow-xl">
            <img 
              src={heroImg} 
              alt="Printing Service" 
              className="w-full h-full object-cover hover:scale-105 transition-transform duration-700"
            />
          </div>
        </div>
      </section>

      {/* Map/List Toggle */}
      <div className="flex items-center justify-between">
        <h2 className="text-2xl font-display font-bold">Nearby Shops</h2>
        <div className="flex bg-muted p-1 rounded-lg">
          <button
            onClick={() => setViewMode("list")}
            className={`px-4 py-1.5 text-sm font-medium rounded-md transition-all ${
              viewMode === "list" ? "bg-white shadow text-primary" : "text-muted-foreground hover:text-foreground"
            }`}
          >
            List
          </button>
          <button
            onClick={() => setViewMode("map")}
            className={`px-4 py-1.5 text-sm font-medium rounded-md transition-all ${
              viewMode === "map" ? "bg-white shadow text-primary" : "text-muted-foreground hover:text-foreground"
            }`}
          >
            Map
          </button>
        </div>
      </div>

      {/* Content Area */}
      {isLoading ? (
        <div className="flex items-center justify-center h-64">
          <Loader2 className="w-8 h-8 animate-spin text-primary" />
        </div>
      ) : viewMode === "list" ? (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
          {sortedShops.map((shop, index) => (
            <motion.div
              key={shop.id}
              initial={{ opacity: 0, y: 20 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ delay: index * 0.1 }}
            >
              <Link href={`/shop/${shop.id}`}>
                <Card className="h-full cursor-pointer hover:shadow-lg hover:border-primary/50 transition-all group overflow-hidden border-transparent shadow-sm bg-white">
                  <div className="relative h-40 overflow-hidden">
                    <img 
                      src={shop.imageUrl || "https://images.unsplash.com/photo-1589829085413-56de8ae18c73?w=400"} 
                      alt={shop.name} 
                      className="w-full h-full object-cover transition-transform duration-500 group-hover:scale-110"
                    />
                    <div className="absolute top-3 right-3">
                       <Badge 
                        variant={shop.status === "active" ? "default" : "secondary"}
                        className={shop.status === "active" ? "bg-green-500/90 hover:bg-green-600 border-0" : "bg-slate-200 text-slate-700"}
                      >
                        {shop.status === "active" ? "Active Now" : shop.status === "busy" ? "Busy" : "Closed"}
                      </Badge>
                    </div>
                  </div>
                  <CardHeader className="pb-2">
                    <div className="flex justify-between items-start">
                      <h3 className="font-display font-bold text-lg">{shop.name}</h3>
                      <div className="flex items-center gap-1 text-yellow-500 text-sm font-bold">
                        <Star className="w-4 h-4 fill-current" />
                        {shop.rating}
                      </div>
                    </div>
                    <p className="text-sm text-muted-foreground flex items-center gap-1">
                      <MapPin className="w-3.5 h-3.5" /> {shop.location} • {calculateDistance(shop.latitude, shop.longitude)}km
                    </p>
                  </CardHeader>
                  <CardContent className="pb-2">
                     <div className="flex items-center gap-4 text-sm">
                        <div className="flex flex-col">
                          <span className="text-muted-foreground text-xs">Color</span>
                          <span className="font-semibold text-primary">K{parseFloat(shop.priceColor).toFixed(2)}</span>
                        </div>
                        <div className="w-px h-8 bg-border"></div>
                        <div className="flex flex-col">
                          <span className="text-muted-foreground text-xs">B&W</span>
                          <span className="font-semibold text-foreground">K{parseFloat(shop.priceBW).toFixed(2)}</span>
                        </div>
                     </div>
                  </CardContent>
                  <CardFooter className="pt-2">
                    <Button variant="ghost" className="w-full justify-between hover:bg-primary/5 hover:text-primary group-hover:translate-x-1 transition-transform">
                      Select Shop <ArrowRight className="w-4 h-4" />
                    </Button>
                  </CardFooter>
                </Card>
              </Link>
            </motion.div>
          ))}
        </div>
      ) : (
        <div className="relative w-full h-[500px] rounded-2xl overflow-hidden border bg-slate-100 shadow-inner">
          <img src={mapBg} alt="Map" className="w-full h-full object-cover opacity-50" />
          {sortedShops.map((shop, idx) => (
            <Link key={shop.id} href={`/shop/${shop.id}`}>
              <div 
                className="absolute transform -translate-x-1/2 -translate-y-1/2 cursor-pointer group"
                style={{ left: `${20 + idx * 25}%`, top: `${30 + (idx % 3) * 20}%` }}
              >
                <div className={`relative flex items-center justify-center w-10 h-10 rounded-full shadow-lg transition-transform hover:scale-110 ${
                  shop.status === "active" ? "bg-primary text-primary-foreground" : "bg-gray-400 text-white"
                }`}>
                  <Printer className="w-5 h-5" />
                  <div className="absolute -bottom-1 w-2 h-2 bg-current rotate-45"></div>
                </div>
                <div className="absolute top-full mt-2 left-1/2 -translate-x-1/2 bg-white px-3 py-1 rounded-md shadow-md text-xs font-bold whitespace-nowrap opacity-0 group-hover:opacity-100 transition-opacity z-10 pointer-events-none">
                  {shop.name}
                </div>
              </div>
            </Link>
          ))}
          <div className="absolute bottom-4 left-4 bg-white/90 backdrop-blur p-3 rounded-lg shadow text-xs space-y-1">
            <div className="flex items-center gap-2"><div className="w-3 h-3 rounded-full bg-primary"></div> Active</div>
            <div className="flex items-center gap-2"><div className="w-3 h-3 rounded-full bg-gray-400"></div> Closed/Busy</div>
          </div>
        </div>
      )}
    </div>
  );
}
