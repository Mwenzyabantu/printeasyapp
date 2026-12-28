import { useState } from "react";
import { Link } from "wouter";
import { MOCK_BUSINESS_ORDERS, BusinessOrder } from "@/lib/mock-data";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Switch } from "@/components/ui/switch";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { 
  Clock, 
  Printer, 
  CheckCircle2, 
  AlertCircle, 
  TrendingUp, 
  Users, 
  DollarSign,
  MoreHorizontal,
  Bell
} from "lucide-react";
import { motion } from "framer-motion";

export default function BusinessDashboard() {
  const [isShopOpen, setIsShopOpen] = useState(true);
  
  const pendingOrders = MOCK_BUSINESS_ORDERS.filter(o => o.status === "requested");
  const activeOrders = MOCK_BUSINESS_ORDERS.filter(o => ["printing", "paid_reserved"].includes(o.status));
  const readyOrders = MOCK_BUSINESS_ORDERS.filter(o => o.status === "ready_for_pickup");

  return (
    <div className="space-y-8">
      {/* Header Stats */}
      <div className="flex flex-col md:flex-row justify-between items-start md:items-center gap-4">
        <div>
          <h1 className="text-3xl font-display font-bold">Dashboard</h1>
          <p className="text-muted-foreground">Welcome back, FastPrint Campus</p>
        </div>
        <div className="flex items-center gap-4 bg-white p-2 rounded-xl border shadow-sm">
          <span className={`text-sm font-medium ${isShopOpen ? "text-green-600" : "text-muted-foreground"}`}>
            {isShopOpen ? "Shop is Open" : "Shop is Closed"}
          </span>
          <Switch checked={isShopOpen} onCheckedChange={setIsShopOpen} />
        </div>
      </div>

      {/* KPI Cards */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <Card>
          <CardContent className="p-6 flex items-center gap-4">
            <div className="p-3 bg-primary/10 rounded-full text-primary">
              <TrendingUp className="w-6 h-6" />
            </div>
            <div>
              <p className="text-sm text-muted-foreground">Today's Revenue</p>
              <h3 className="text-2xl font-bold">K1,240.50</h3>
            </div>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="p-6 flex items-center gap-4">
            <div className="p-3 bg-orange-100 rounded-full text-orange-600">
              <Printer className="w-6 h-6" />
            </div>
            <div>
              <p className="text-sm text-muted-foreground">Active Jobs</p>
              <h3 className="text-2xl font-bold">{activeOrders.length}</h3>
            </div>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="p-6 flex items-center gap-4">
            <div className="p-3 bg-blue-100 rounded-full text-blue-600">
              <Users className="w-6 h-6" />
            </div>
            <div>
              <p className="text-sm text-muted-foreground">New Requests</p>
              <h3 className="text-2xl font-bold">{pendingOrders.length}</h3>
            </div>
          </CardContent>
        </Card>
      </div>

      {/* Order Management */}
      <Tabs defaultValue="incoming" className="w-full">
        <TabsList className="grid w-full grid-cols-3 mb-8">
          <TabsTrigger value="incoming" className="relative">
            Incoming
            {pendingOrders.length > 0 && (
              <span className="absolute -top-1 -right-1 w-5 h-5 bg-red-500 text-white text-xs rounded-full flex items-center justify-center">
                {pendingOrders.length}
              </span>
            )}
          </TabsTrigger>
          <TabsTrigger value="active">Printing</TabsTrigger>
          <TabsTrigger value="ready">Ready</TabsTrigger>
        </TabsList>

        <TabsContent value="incoming" className="space-y-4">
          {pendingOrders.length === 0 ? (
            <div className="text-center py-12 text-muted-foreground">No new requests</div>
          ) : (
            pendingOrders.map((order) => (
              <OrderCard key={order.id} order={order} actionLabel="Review Quote" />
            ))
          )}
        </TabsContent>

        <TabsContent value="active" className="space-y-4">
          {activeOrders.map((order) => (
            <OrderCard key={order.id} order={order} actionLabel="Mark Ready" />
          ))}
        </TabsContent>

        <TabsContent value="ready" className="space-y-4">
          {readyOrders.map((order) => (
            <OrderCard key={order.id} order={order} actionLabel="Complete" />
          ))}
        </TabsContent>
      </Tabs>
    </div>
  );
}

function OrderCard({ order, actionLabel }: { order: BusinessOrder; actionLabel: string }) {
  return (
    <motion.div
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
    >
      <Link href={`/business/orders/${order.id}`}>
        <Card className="hover:shadow-md transition-shadow cursor-pointer group">
          <CardContent className="p-6 flex items-center justify-between gap-4">
            <div className="flex items-center gap-4">
              <div className="w-12 h-12 rounded-full bg-slate-100 flex items-center justify-center text-lg font-bold text-slate-500">
                {order.customerName.charAt(0)}
              </div>
              <div>
                <h4 className="font-bold text-lg group-hover:text-primary transition-colors">{order.customerName}</h4>
                <div className="flex items-center gap-2 text-sm text-muted-foreground">
                  <Clock className="w-3 h-3" /> {order.date}
                  <span>•</span>
                  <span>{order.items.length} item(s)</span>
                </div>
              </div>
            </div>
            
            <div className="flex items-center gap-4">
               <div className="text-right hidden md:block">
                 {order.total > 0 ? (
                   <p className="font-bold text-lg">K{order.total.toFixed(2)}</p>
                 ) : (
                   <Badge variant="secondary">Needs Quote</Badge>
                 )}
               </div>
               <Button size="sm" className="group-hover:translate-x-1 transition-transform">
                 {actionLabel}
               </Button>
            </div>
          </CardContent>
        </Card>
      </Link>
    </motion.div>
  );
}
