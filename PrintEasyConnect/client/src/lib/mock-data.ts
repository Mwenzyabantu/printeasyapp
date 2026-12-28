import { User, Printer, MapPin, FileText, Clock, CheckCircle, XCircle } from "lucide-react";

// --- Core Types ---

export interface Shop {
  id: string;
  name: string;
  location: string;
  distance: number; // Changed to number for calculations (km)
  priceColor: number;
  priceBW: number;
  rating: number;
  status: "active" | "busy" | "closed";
  imageUrl: string;
  coordinates: { x: number; y: number };
  services: {
    binding: number;
    staple: number;
    lamination: number;
    hole_punch: number;
  };
  rushMultipliers: {
    standard: number; // 1.0
    express: number;  // 1.5
    urgent: number;   // 2.0
  };
  deliveryBaseRate: number;
}

export interface OrderItem {
  fileName: string;
  totalPages: number;
  colorPages: number;
  bwPages: number;
  copies: number;
  finishing: {
    binding?: boolean;
    staple?: boolean;
    lamination?: boolean;
    hole_punch?: boolean;
  };
}

export type OrderStatus = 
  | "requested" 
  | "quoted" 
  | "accepted" 
  | "paid_reserved" 
  | "printing" 
  | "printed" 
  | "ready_for_pickup" 
  | "out_for_delivery" 
  | "completed" 
  | "disputed" 
  | "cancelled";

export interface Order {
  id: string;
  shopId: string;
  shopName: string;
  customerId: string;
  customerName: string;
  date: string;
  status: OrderStatus;
  items: OrderItem[];
  
  // Pricing Breakdown
  costPrinting: number;
  costFinishing: number;
  costDelivery: number;
  rushMultiplier: number;
  platformFee: number;
  total: number;
  
  // Delivery/Pickup
  deliveryMethod: "pickup" | "delivery";
  pickupCode?: string; // Generated after payment
  deliveryAddress?: string;
  
  // Proof
  proofImageUrl?: string;
  
  // Timestamps
  eta?: string;
}

export interface BusinessOrder extends Order {
  // This extends Order so it has all the same fields plus potentially business specific views if needed
  // For now, it's just an alias or extension for clarity in business contexts
  customerAvatar?: string;
}


// --- Mock Data ---

export const MOCK_SHOPS: Shop[] = [
  {
    id: "1",
    name: "FastPrint Campus",
    location: "Student Union Building",
    distance: 0.2,
    priceColor: 5.0,
    priceBW: 1.5,
    rating: 4.8,
    status: "active",
    imageUrl: "https://images.unsplash.com/photo-1562564025-51dc115152f2?auto=format&fit=crop&q=80&w=1000",
    coordinates: { x: 20, y: 30 },
    services: {
      binding: 15.0,
      staple: 2.0,
      lamination: 10.0,
      hole_punch: 1.0,
    },
    rushMultipliers: { standard: 1.0, express: 1.5, urgent: 2.0 },
    deliveryBaseRate: 20.0,
  },
  {
    id: "2",
    name: "City Copy Center",
    location: "124 Main Street",
    distance: 1.5,
    priceColor: 4.5,
    priceBW: 1.2,
    rating: 4.5,
    status: "busy",
    imageUrl: "https://images.unsplash.com/photo-1497215728101-856f4ea42174?auto=format&fit=crop&q=80&w=1000",
    coordinates: { x: 60, y: 45 },
    services: {
      binding: 12.0,
      staple: 1.5,
      lamination: 8.0,
      hole_punch: 0.5,
    },
    rushMultipliers: { standard: 1.0, express: 1.4, urgent: 1.8 },
    deliveryBaseRate: 25.0,
  },
];

export const MOCK_ORDERS: Order[] = [
  {
    id: "ORD-7829",
    shopId: "1",
    shopName: "FastPrint Campus",
    customerId: "user1",
    customerName: "Alice M.",
    date: "2024-05-20 14:30",
    status: "ready_for_pickup",
    items: [
      { 
        fileName: "Thesis_Final.pdf", 
        totalPages: 45, 
        colorPages: 5, 
        bwPages: 40, 
        copies: 1, 
        finishing: { binding: true } 
      }
    ],
    costPrinting: 85.0, // Mock calc
    costFinishing: 15.0,
    costDelivery: 0,
    rushMultiplier: 1.0,
    platformFee: 5.0,
    total: 105.0,
    deliveryMethod: "pickup",
    pickupCode: "8921",
  },
  {
    id: "ORD-9921",
    shopId: "1",
    shopName: "FastPrint Campus",
    customerId: "user2",
    customerName: "John Doe",
    date: "Just Now",
    status: "requested",
    items: [
      { 
        fileName: "Project_Proposal.pdf", 
        totalPages: 10, 
        colorPages: 10, 
        bwPages: 0, 
        copies: 2, 
        finishing: { staple: true } 
      }
    ],
    costPrinting: 100.0,
    costFinishing: 4.0,
    costDelivery: 20.0,
    rushMultiplier: 1.0,
    platformFee: 6.2,
    total: 130.2,
    deliveryMethod: "delivery",
    deliveryAddress: "Room 304, Hostel B",
  }
];

export const MOCK_BUSINESS_ORDERS: BusinessOrder[] = MOCK_ORDERS.map(o => ({
    ...o,
    customerAvatar: undefined // Mock placeholder
}));
