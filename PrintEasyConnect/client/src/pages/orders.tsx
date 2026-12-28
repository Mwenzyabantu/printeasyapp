import { MOCK_ORDERS } from "@/lib/mock-data";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { FileText, Clock, CheckCircle2, Loader2, MoreHorizontal } from "lucide-react";

export default function Orders() {
  const getStatusColor = (status: string) => {
    switch (status) {
      case "completed": return "bg-green-500/15 text-green-700 hover:bg-green-500/25";
      case "ready_for_pickup": return "bg-blue-500/15 text-blue-700 hover:bg-blue-500/25";
      case "printing": return "bg-orange-500/15 text-orange-700 hover:bg-orange-500/25";
      case "requested": return "bg-slate-500/15 text-slate-700 hover:bg-slate-500/25";
      default: return "bg-slate-100 text-slate-700";
    }
  };

  return (
    <div className="max-w-4xl mx-auto space-y-8">
      <div className="flex items-center justify-between">
        <h1 className="text-3xl font-display font-bold">My Orders</h1>
        <Button variant="outline">History</Button>
      </div>

      <div className="space-y-4">
        {MOCK_ORDERS.map((order) => (
          <Card key={order.id} className="overflow-hidden hover:shadow-md transition-shadow">
            <CardHeader className="bg-muted/30 border-b py-4">
              <div className="flex items-center justify-between">
                <div className="flex gap-4 items-center">
                  <span className="font-mono text-sm text-muted-foreground">#{order.id}</span>
                  <span className="text-sm font-medium">{order.shopName}</span>
                  <span className="text-xs text-muted-foreground hidden sm:inline-block">{order.date}</span>
                </div>
                <Badge className={`border-0 shadow-none ${getStatusColor(order.status)}`}>
                  {order.status.replace(/_/g, " ").toUpperCase()}
                </Badge>
              </div>
            </CardHeader>
            <CardContent className="p-6">
              <div className="flex flex-col md:flex-row md:items-center justify-between gap-6">
                <div className="space-y-3">
                   {order.items.map((item, idx) => (
                     <div key={idx} className="flex items-center gap-3">
                       <div className="p-2 bg-primary/10 rounded text-primary">
                         <FileText className="w-4 h-4" />
                       </div>
                       <div>
                         <p className="font-medium text-sm">{item.fileName}</p>
                         <p className="text-xs text-muted-foreground">
                           {item.totalPages} pages • {item.colorPages > 0 ? `${item.colorPages} Color` : "B&W"}
                         </p>
                       </div>
                     </div>
                   ))}
                </div>
                
                <div className="flex items-center gap-6 pt-4 md:pt-0 border-t md:border-t-0 md:border-l pl-0 md:pl-6">
                  <div className="text-right">
                    <p className="text-xs text-muted-foreground">Total Amount</p>
                    <p className="text-xl font-bold">K{order.total.toFixed(2)}</p>
                  </div>
                  
                  <div className="flex gap-2">
                    {order.status === "ready_for_pickup" && (
                      <Button className="bg-green-600 hover:bg-green-700">Collect</Button>
                    )}
                    {order.status === "requested" && (
                       <Button variant="destructive" size="sm">Cancel</Button>
                    )}
                    <Button variant="ghost" size="icon">
                      <MoreHorizontal className="w-5 h-5" />
                    </Button>
                  </div>
                </div>
              </div>
            </CardContent>
          </Card>
        ))}
      </div>
    </div>
  );
}
