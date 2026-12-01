import React, { useState, useEffect } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import {
  ArrowLeft,
  QrCode,
  Printer,
  Share2,
  Clock,
  ShieldCheck,
  MapPin,
  ExternalLink,
  CheckCircle2,
  AlertCircle,
} from 'lucide-react';
import {
  Breadcrumb,
  Badge,
  Button,
  Card,
  Alert,
  Skeleton,
} from '../../components/common';
import { orderService } from '../../services/orderService';
import { batchService } from '../../services/batchService';
import { openWhatsAppShare } from '../../utils/whatsapp';
import { getApiErrorMessage } from '../../utils/apiError';
import type { Order } from '../../types/order';
import type { BatchParticipant } from '../../types/batch';

export const PickupTokenPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const [searchParams] = useSearchParams();
  const isPledge = searchParams.get('type') === 'pledge';

  const isValidId = Boolean(id && /^\d+$/.test(id));
  const [order, setOrder] = useState<Order | null>(null);
  const [pledge, setPledge] = useState<BatchParticipant | null>(null);
  const [isLoading, setIsLoading] = useState(isValidId);
  const [loadError, setLoadError] = useState<string | null>(isValidId ? null : 'Invalid pickup pass reference.');

  useEffect(() => {
    let ignore = false;
    if (!id || !/^\d+$/.test(id)) {
      return;
    }

    const req = isPledge
      ? batchService.getPledgeById(id).then((data) => {
          if (!ignore) {
            setPledge(data);
            setOrder(null);
            setLoadError(null);
          }
        })
      : orderService.getOrderById(id).then((data) => {
          if (!ignore) {
            setOrder(data);
            setPledge(null);
            setLoadError(null);
          }
        });

    req
      .catch((err: unknown) => {
        if (!ignore) {
          setLoadError(getApiErrorMessage(err, 'Unable to load pickup pass details.'));
        }
      })
      .finally(() => {
        if (!ignore) setIsLoading(false);
      });

    return () => {
      ignore = true;
    };
  }, [id, isPledge]);

  if (isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-8 w-64" />
        <Skeleton className="h-36 w-full rounded-3xl" />
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8">
          <Skeleton className="lg:col-span-6 h-96 rounded-2xl" />
          <Skeleton className="lg:col-span-6 h-96 rounded-2xl" />
        </div>
      </div>
    );
  }

  if (loadError || (!order && !pledge)) {
    return (
      <div className="space-y-6 max-w-2xl mx-auto py-8">
        <Alert variant="error" title="Pickup Pass Unavailable">
          {loadError || 'This order or pledge could not be found.'}
        </Alert>
        <Link to="/orders">
          <Button variant="outline" leftIcon={<ArrowLeft className="w-4 h-4" />}>
            Back to My Orders
          </Button>
        </Link>
      </div>
    );
  }

  const detailRoute = `/orders/${id}${isPledge ? '?type=pledge' : ''}`;
  const isCancelled = order
    ? order.status === 'CANCELLED'
    : pledge?.status === 'CANCELLED' || pledge?.status === 'RELEASED';
  const isPaid = order
    ? order.paymentStatus === 'VERIFIED' || order.paymentStatus === 'PAID'
    : pledge?.status === 'PAID';
  const passCode = order ? order.orderNumber : pledge!.commitmentCode;
  const pickupPin = order ? order.pickupPin : pledge!.pickupPin;
  const utrReference = order ? order.utrReference : pledge!.utrReference;
  const settledTotal = order ? order.finalTotal : pledge!.totalAmount;
  const totalSavings = order ? order.discountAmount : pledge!.savings;
  const isHomeDelivery = order?.fulfillmentType === 'HOME_DELIVERY';

  if (isCancelled) {
    return (
      <div className="space-y-6 max-w-2xl mx-auto py-8 animate-in fade-in duration-300">
        <Card padding="lg" className="space-y-4 border border-rose-200 dark:border-rose-800 bg-rose-50/60 dark:bg-rose-950/30">
          <div className="flex items-center gap-2 text-rose-800 dark:text-rose-300 font-bold">
            <AlertCircle className="w-5 h-5" />
            <span>Pass Unavailable — Cancelled</span>
          </div>
          <p className="text-xs text-slate-600 dark:text-slate-300 leading-relaxed">
            <strong>#{passCode}</strong> has been cancelled and its pickup pass is no longer active.
          </p>
          <div className="flex gap-3">
            <Link to={detailRoute}>
              <Button variant="outline" size="sm">
                View Details
              </Button>
            </Link>
            <Link to="/orders">
              <Button variant="primary" size="sm">
                Back to My Orders
              </Button>
            </Link>
          </div>
        </Card>
      </div>
    );
  }

  if (!isPaid || !pickupPin) {
    return (
      <div className="space-y-6 max-w-2xl mx-auto py-8 animate-in fade-in duration-300">
        <Card padding="lg" className="space-y-4 border border-amber-200 dark:border-amber-800 bg-amber-50/60 dark:bg-amber-950/30">
          <div className="flex items-center gap-2 text-amber-800 dark:text-amber-300 font-bold">
            <AlertCircle className="w-5 h-5" />
            <span>Payment Verification Required</span>
          </div>
          <p className="text-xs text-slate-600 dark:text-slate-300 leading-relaxed">
            A pickup PIN and digital QR token are generated once your 12-digit UPI UTR reference is verified for <strong>#{passCode}</strong>.
          </p>
          <div className="flex gap-3">
            <Link to={detailRoute}>
              <Button variant="primary" size="sm">
                Submit 12-Digit UTR Reference →
              </Button>
            </Link>
            <Link to="/orders">
              <Button variant="outline" size="sm">
                Back to My Orders
              </Button>
            </Link>
          </div>
        </Card>
      </div>
    );
  }

  const shareText = `NeighbourBuy Hub Pickup Pass (#${passCode})\nBackup PIN: ${pickupPin}\nTotal Settled: ₹${settledTotal.toLocaleString('en-IN')}\nHub: Madhapur Community Hub - Gate 1`;

  return (
    <div className="space-y-6 animate-in fade-in duration-300">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-slate-200 dark:border-slate-800 pb-3">
        <Breadcrumb
          items={[
            { label: 'My Orders', href: '/orders' },
            { label: `#${passCode}`, href: detailRoute },
            { label: 'Pickup Token' },
          ]}
        />

        <Link
          to="/orders"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 dark:text-slate-300 hover:text-emerald-700 dark:hover:text-emerald-400 self-start sm:self-auto"
        >
          <ArrowLeft className="w-3.5 h-3.5" />
          <span>Back to My Orders</span>
        </Link>
      </div>

      <div className="rounded-3xl bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 dark:border-emerald-900 p-6 sm:p-8 flex flex-col md:flex-row items-start md:items-center justify-between gap-6 shadow-xs">
        <div className="space-y-2">
          <Badge variant="green" size="md">
            {isHomeDelivery ? 'DOORSTEP DELIVERY • VERIFIED PASS' : 'READY FOR HUB PICKUP • VERIFIED PASS'}
          </Badge>
          <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white tracking-tight">
            {isHomeDelivery
              ? `Your Delivery Pass #${passCode} is Confirmed!`
              : `Your Pass #${passCode} is Confirmed for Madhapur Hub!`}
          </h1>
          <p className="text-xs sm:text-sm text-slate-600 dark:text-slate-300">
            {isHomeDelivery
              ? `Share this backup PIN with the delivery partner on arrival at ${order?.deliveryAddress || 'your delivery address'}.`
              : 'Present this digital pass and backup PIN at Madhapur Community Hub – Gate 1 to collect your allocation.'}
          </p>
        </div>

        <div className="flex flex-col gap-2 w-full md:w-auto">
          <div className="p-3 bg-white dark:bg-slate-900 rounded-xl border border-emerald-200 dark:border-emerald-900 text-xs text-slate-800 dark:text-slate-200">
            <div className="text-[10px] uppercase font-bold text-slate-400 flex items-center gap-1">
              <Clock className="w-3 h-3 text-emerald-600" />
              WINDOW
            </div>
            <div className="font-bold text-sm mt-0.5">Thursday, 4:00 PM – 7:00 PM</div>
          </div>

          <div className="p-3 bg-white dark:bg-slate-900 rounded-xl border border-emerald-200 dark:border-emerald-900 text-xs text-slate-800 dark:text-slate-200">
            <div className="text-[10px] uppercase font-bold text-slate-400 flex items-center gap-1">
              <ShieldCheck className="w-3 h-3 text-emerald-600" />
              RECONCILED UTR
            </div>
            <div className="font-bold font-mono text-xs mt-0.5 text-emerald-700 dark:text-emerald-400">
              {utrReference}
            </div>
          </div>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        <div className="lg:col-span-6 space-y-4">
          <Card padding="none" className="overflow-hidden border-2 border-emerald-700 dark:border-emerald-600 shadow-md">
            <div className="bg-emerald-800 text-white p-4 flex items-center justify-between">
              <div>
                <div className="text-[10px] uppercase font-bold tracking-wider opacity-80">
                  NeighbourBuy Verified Pass
                </div>
                <div className="text-sm font-bold mt-0.5">#{passCode}</div>
              </div>
              <span className="text-xs bg-emerald-700 px-2.5 py-1 rounded-full font-bold">
                {isPledge ? `Batch #${pledge?.batchCode || pledge?.groupPurchaseId}` : 'Direct Order'}
              </span>
            </div>

            <div className="p-8 flex flex-col items-center justify-center text-center space-y-6 bg-white dark:bg-slate-900">
              <div className="relative p-4 rounded-3xl border-2 border-slate-100 dark:border-slate-800 bg-white shadow-inner">
                <QrCode className="w-56 h-56 text-slate-900" />
                <div className="absolute inset-0 flex items-center justify-center">
                  <div className="w-12 h-12 rounded-full bg-emerald-600 border-4 border-white text-white flex items-center justify-center shadow-md">
                    <CheckCircle2 className="w-7 h-7" />
                  </div>
                </div>
              </div>

              <div className="text-xs font-semibold text-slate-400 tracking-wider uppercase">
                SCAN OR VERIFY PIN AT HUB DESK
              </div>

              <div className="w-full max-w-xs p-4 rounded-2xl bg-indigo-50/70 dark:bg-indigo-950/40 border border-indigo-100 dark:border-indigo-900">
                <div className="text-[10px] uppercase font-bold text-indigo-700 dark:text-indigo-300">
                  MANUAL PICKUP PIN (BACKUP)
                </div>
                <div className="text-3xl font-black text-indigo-950 dark:text-indigo-200 tracking-widest font-mono mt-1">
                  {pickupPin}
                </div>
                <div className="text-[11px] text-indigo-700 dark:text-indigo-400 mt-1">
                  Provide this PIN to the hub coordinator during handover.
                </div>
              </div>

              <div className="flex items-center gap-2 p-3 rounded-xl bg-slate-50 dark:bg-slate-800/60 border border-slate-100 dark:border-slate-800 text-xs text-left w-full">
                <CheckCircle2 className="w-5 h-5 text-emerald-600 flex-shrink-0" />
                <div className="flex-1">
                  <div className="font-bold text-slate-800 dark:text-slate-200">
                    Reconciled via UPI
                  </div>
                  <div className="text-[11px] text-slate-500 font-mono">
                    UTR: {utrReference}
                  </div>
                </div>
                <span className="font-bold text-emerald-700 dark:text-emerald-400">
                  ₹{settledTotal.toLocaleString('en-IN')} PAID
                </span>
              </div>

              <div className="grid grid-cols-2 gap-3 w-full pt-2">
                <Button
                  variant="outline"
                  size="sm"
                  leftIcon={<Printer className="w-4 h-4 text-slate-600" />}
                  onClick={() => window.print()}
                >
                  Print / Save Pass
                </Button>

                <Button
                  variant="primary"
                  size="sm"
                  leftIcon={<Share2 className="w-4 h-4 text-white" />}
                  className="bg-emerald-700 hover:bg-emerald-800"
                  onClick={() => openWhatsAppShare(shareText)}
                >
                  Forward on WhatsApp
                </Button>
              </div>
            </div>
          </Card>
        </div>

        <div className="lg:col-span-6 space-y-6">
          <Card padding="md" className="space-y-4">
            <div className="flex items-center justify-between border-b border-slate-100 dark:border-slate-800 pb-2">
              <span className="text-[11px] font-bold text-slate-400 uppercase tracking-wider">ITEMS ALLOCATED</span>
              <span className="text-xs font-mono text-slate-400">#{passCode}</span>
            </div>

            {order ? (
              <div className="divide-y divide-slate-100 dark:divide-slate-800">
                {order.items.map((item) => (
                  <div key={item.id} className="py-3 first:pt-0 last:pb-0 flex items-center justify-between gap-3">
                    <div>
                      <h4 className="text-sm font-bold text-slate-900 dark:text-white">{item.productName}</h4>
                      <p className="text-xs text-slate-500">
                        {item.quantity} {item.unitLabel || 'units'} × ₹{item.appliedUnitPrice.toLocaleString('en-IN')}
                      </p>
                    </div>
                    <span className="text-sm font-bold text-slate-900 dark:text-white">
                      ₹{item.itemSubtotal.toLocaleString('en-IN')}
                    </span>
                  </div>
                ))}
              </div>
            ) : (
              <div className="flex items-start gap-4">
                <div className="w-16 h-16 rounded-2xl bg-slate-100 dark:bg-slate-800 overflow-hidden flex-shrink-0">
                  <img
                    src={pledge?.productImageUrl || 'https://images.unsplash.com/photo-1586201375761-83865001e31c?auto=format&fit=crop&w=400&q=80'}
                    alt={pledge?.productName || 'Batch product'}
                    className="w-full h-full object-cover"
                  />
                </div>
                <div className="space-y-1">
                  <h4 className="text-base font-bold text-slate-900 dark:text-white">
                    {pledge?.productName}
                  </h4>
                  <p className="text-xs text-slate-500">
                    {pledge?.quantity} {pledge?.unitLabel || 'units'} × ₹{pledge?.unitPrice.toLocaleString('en-IN')}
                  </p>
                </div>
              </div>
            )}

            <div className="border-t border-slate-100 dark:border-slate-800 pt-3 space-y-1.5 text-xs">
              <div className="flex justify-between text-slate-500">
                <span>Your Collective Saving</span>
                <span className="font-semibold text-emerald-700 dark:text-emerald-400">
                  ₹{totalSavings.toLocaleString('en-IN')} saved vs retail
                </span>
              </div>
              <div className="border-t border-slate-100 dark:border-slate-800 pt-2 flex justify-between font-bold text-sm">
                <span>Total Settled</span>
                <span className="text-base font-black">₹{settledTotal.toLocaleString('en-IN')}</span>
              </div>
            </div>
          </Card>

          <Card padding="md" className="space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-1.5 text-xs font-bold text-slate-900 dark:text-white">
                <MapPin className="w-4 h-4 text-emerald-600" />
                <span>MADHAPUR HUB PICKUP</span>
              </div>
              <Badge variant="blue" size="sm">Gate 1</Badge>
            </div>

            <div>
              <h4 className="text-sm font-bold text-slate-900 dark:text-white">
                Madhapur Community Hub – Gate 1
              </h4>
              <p className="text-xs text-slate-500 mt-0.5">
                Near Cyber Towers, Hitec City Main Road, Madhapur, Hyderabad, Telangana – 500081
              </p>
            </div>

            <Button
              variant="outline"
              size="sm"
              leftIcon={<ExternalLink className="w-3.5 h-3.5" />}
              className="w-full mt-2"
              onClick={() => window.open('https://maps.google.com/?q=Cyber+Towers+Madhapur+Hyderabad', '_blank')}
            >
              Get Directions on Google Maps
            </Button>
          </Card>
        </div>
      </div>
    </div>
  );
};
