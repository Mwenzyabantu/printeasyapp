import { useState } from "react";
import { useRoute, useLocation } from "wouter";
import { MOCK_BUSINESS_ORDERS } from "@/lib/mock-data";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { Label } from "@/components/ui/label";
import { useToast } from "@/hooks/use-toast";
import { ArrowLeft, FileText, Send, Printer, CheckCircle2, User } from "lucide-react";

export default function BusinessOrderDetails() {
  const [match, params] = useRoute("/business/orders/:id");
  const [location, setLocation] = useLocation();
  const { toast } = useToast();
  const order = MOCK_BUSINESS_ORDERS.find((o) => o.id === params?.id);

  const [quoteAmount, setQuoteAmount] = useState("0.00");
  const [responseNote, setResponseNote] = useState("");

  if (!order) return <div>Order not found</div>;

  const handleSendQuote = () => {
    toast({
      title: "Quote Sent",
      description: `Quote of K${quoteAmount} sent to ${order.customerName}`,
    });
    setLocation("/business");
  };

  const handleUpdateStatus = (newStatus: string) => {
    toast({
      title: "Status Updated",
      description: `Order marked as ${newStatus}`,
    });
    setLocation("/business");
  };

  return (
    <div className="max-w-3xl mx-auto space-y-6">
      <Button variant="ghost" onClick={() => setLocation("/business")} className="pl-0">
        <ArrowLeft className="w-4 h-4 mr-2" /> Back to Dashboard
      </Button>

      <div className="flex items-center justify-between">
        <h1 className="text-3xl font-display font-bold">Order #{order.id}</h1>
        <div className="px-3 py-1 rounded-full bg-slate-100 text-slate-700 font-medium text-sm uppercase">
          {order.status.replace("_", " ")}
        </div>
      </div>

      <div className="grid md:grid-cols-3 gap-6">
        {/* Customer Info */}
        <Card className="md:col-span-1 h-fit">
          <CardHeader>
            <CardTitle className="text-lg">Customer</CardTitle>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="flex items-center gap-3">
              <div className="w-10 h-10 rounded-full bg-slate-100 flex items-center justify-center">
                <User className="w-5 h-5 text-slate-500" />
              </div>
              <div>
                <p className="font-medium">{order.customerName}</p>
                <p className="text-xs text-muted-foreground">Reliable Customer</p>
              </div>
            </div>
          </CardContent>
        </Card>

        {/* Order Details & Action */}
        <div className="md:col-span-2 space-y-6">
          <Card>
            <CardHeader>
              <CardTitle className="text-lg">Files to Print</CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              {order.items.map((item, idx) => (
                <div key={idx} className="flex items-center justify-between p-3 bg-slate-50 rounded-lg">
                  <div className="flex items-center gap-3">
                    <FileText className="w-5 h-5 text-primary" />
                    <div>
                      <p className="font-medium text-sm">{item.fileName}</p>
                      <p className="text-xs text-muted-foreground">
                        {item.totalPages} pages • {item.colorPages > 0 ? "Color" : "B&W"} • {item.copies} copies
                      </p>
                    </div>
                  </div>
                  <Button variant="outline" size="sm">Preview</Button>
                </div>
              ))}
            </CardContent>
          </Card>

          {/* Action Area */}
          <Card className="border-primary/20 shadow-md">
             <CardHeader>
               <CardTitle className="text-lg">
                 {order.status === "requested" ? "Create Quote" : "Manage Order"}
               </CardTitle>
             </CardHeader>
             <CardContent className="space-y-4">
               {order.status === "requested" ? (
                 <>
                   <div className="grid grid-cols-2 gap-4">
                     <div className="space-y-2">
                       <Label>Total Amount (K)</Label>
                       <Input 
                         type="number" 
                         placeholder="0.00" 
                         value={quoteAmount}
                         onChange={(e) => setQuoteAmount(e.target.value)}
                         className="text-lg font-bold"
                       />
                     </div>
                     <div className="space-y-2">
                       <Label>Estimated Time</Label>
                       <Input placeholder="e.g. 30 mins" />
                     </div>
                   </div>
                   <div className="space-y-2">
                     <Label>Message to Customer</Label>
                     <Textarea 
                       placeholder="Add a note about the order..." 
                       value={responseNote}
                       onChange={(e) => setResponseNote(e.target.value)}
                     />
                   </div>
                   <Button className="w-full" onClick={handleSendQuote}>
                     <Send className="w-4 h-4 mr-2" /> Send Quote
                   </Button>
                 </>
               ) : (
                 <div className="grid grid-cols-2 gap-4">
                   <Button 
                     className="h-20 flex flex-col gap-2" 
                     variant="outline"
                     onClick={() => handleUpdateStatus("Printing")}
                   >
                     <Printer className="w-6 h-6" />
                     Start Printing
                   </Button>
                   <Button 
                     className="h-20 flex flex-col gap-2 bg-green-600 hover:bg-green-700"
                     onClick={() => handleUpdateStatus("Ready")}
                   >
                     <CheckCircle2 className="w-6 h-6" />
                     Mark Ready
                   </Button>
                 </div>
               )}
             </CardContent>
          </Card>
        </div>
      </div>
    </div>
  );
}
