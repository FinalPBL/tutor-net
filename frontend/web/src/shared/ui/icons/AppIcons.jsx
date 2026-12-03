import React from 'react'
import { ICON_SIZES, ICON_STROKE_WIDTH } from './iconTokens'

const renderPaths = paths => React.createElement(React.Fragment, null, paths)

const createIcon = (paths) =>
  function Icon({ size = 'navigation', className = ICON_SIZES[size] ?? ICON_SIZES.navigation }) {
    return (
      <svg
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        strokeWidth={ICON_STROKE_WIDTH}
        strokeLinecap="round"
        strokeLinejoin="round"
        className={className}
        aria-hidden="true"
        focusable="false"
      >
        {renderPaths(paths)}
      </svg>
    );
  };

export const HomeIcon = createIcon(<path d="M3 11l9-8 9 8v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z" />);
export const UsersIcon = createIcon(
  <>
    <circle cx="9" cy="8" r="3.5" />
    <path d="M2.5 20a6.5 6.5 0 0 1 13 0" />
    <circle cx="17" cy="9" r="2.5" />
    <path d="M17 14.5a5 5 0 0 1 4.5 5" />
  </>,
);
export const BriefcaseIcon = createIcon(
  <>
    <rect x="3" y="7" width="18" height="13" rx="2" />
    <path d="M9 7V5a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2M3 13h18" />
  </>,
);
export const MessagesSquareIcon = createIcon(<><path d="M14 9a2 2 0 0 1-2 2H6l-4 4V4a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2z" /><path d="M18 9h2a2 2 0 0 1 2 2v11l-4-4h-6a2 2 0 0 1-2-2v-1" /></>);
export const MessageIcon = createIcon(<path d="M21 12a8 8 0 0 1-11.5 7.2L4 20l1-4.5A8 8 0 1 1 21 12z" />);
export const BellIcon = createIcon(
  <>
    <path d="M6 9a6 6 0 0 1 12 0c0 6 2 7 2 7H4s2-1 2-7z" />
    <path d="M10 20a2 2 0 0 0 4 0" />
  </>,
);
export const SearchIcon = createIcon(
  <>
    <circle cx="11" cy="11" r="7" />
    <path d="M20 20l-4-4" />
  </>,
);
export const ThumbUpIcon = createIcon(
  <path d="M7 11v9H4v-9zM7 11l4-7a2 2 0 0 1 2 2v4h5.5a2 2 0 0 1 2 2.3l-1 6a2 2 0 0 1-2 1.7H7" />,
);
export const CommentIcon = createIcon(<path d="M4 5h16v11H9l-5 4z" />);
export const BookmarkIcon = createIcon(<path d="M6 3h12v18l-6-4-6 4z" />);
export const SendIcon = createIcon(<path d="M21 3L10 14M21 3l-7 18-4-7-7-4z" />);
export const CheckIcon = createIcon(<path d="M5 12l4 4L19 6" />);
export const FileIcon = createIcon(
  <>
    <path d="M6 3h8l4 4v14H6z" />
    <path d="M14 3v5h5M9 13h6M9 17h6" />
  </>,
);
export const PhotoIcon = createIcon(
  <>
    <rect x="3" y="4" width="18" height="16" rx="2" />
    <circle cx="8.5" cy="9" r="1.5" />
    <path d="M4 17l5-5 3 3 2-2 6 5" />
  </>,
);
export const PinIcon = createIcon(
  <>
    <path d="M12 21s7-6 7-11a7 7 0 0 0-14 0c0 5 7 11 7 11z" />
    <circle cx="12" cy="10" r="2.5" />
  </>,
);
export const PlusCircleIcon = createIcon(
  <>
    <circle cx="12" cy="12" r="9" />
    <path d="M12 8v8M8 12h8" />
  </>,
);
export const ArticleIcon = createIcon(
  <>
    <rect x="3" y="4" width="18" height="16" rx="2" />
    <path d="M7 9h10M7 13h6" />
  </>,
);
export const BookIcon = createIcon(<path d="M5 4h11a3 3 0 0 1 3 3v13H8a3 3 0 0 1-3-3zM5 17a3 3 0 0 1 3-3h11" />);
export const GraduationCapIcon = createIcon(
  <>
    <path d="m3 9 9-5 9 5-9 5-9-5z" />
    <path d="M7 11.5V16c2.8 2.2 7.2 2.2 10 0v-4.5M21 10v5" />
  </>,
);
export const CloseIcon = createIcon(<path d="M6 6l12 12M18 6L6 18" />);
export const MinusIcon = createIcon(<path d="M5 12h14" />);
export const ChevronDownIcon = createIcon(<path d="M6 9l6 6 6-6" />);
export const ChevronRightIcon = createIcon(<path d="M9 6l6 6-6 6" />);
export const MoreIcon = createIcon(
  <>
    <circle cx="5" cy="12" r="1" />
    <circle cx="12" cy="12" r="1" />
    <circle cx="19" cy="12" r="1" />
  </>,
);
export const CalendarIcon = createIcon(
  <>
    <rect x="4" y="5" width="16" height="16" rx="2" />
    <path d="M8 3v4M16 3v4M4 10h16" />
  </>,
)
export const ClockIcon = createIcon(
  <>
    <circle cx="12" cy="12" r="9" />
    <path d="M12 7v5l3 2" />
  </>,
)
export const ComposeIcon = createIcon(
  <><path d="M12 4H5a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2h13a2 2 0 0 0 2-2v-7" /><path d="m16 3 5 5-10 10-5 1 1-5zM14 5l5 5" /></>,
);

export const PencilIcon = createIcon(
  <><path d="M4 20h4L19 9a2.8 2.8 0 0 0-4-4L4 16z" /><path d="m13.5 6.5 4 4" /></>,
);

export const ArrowLeftIcon = createIcon(<path d="M19 12H5m7-7-7 7 7 7" />);
export const CameraIcon = createIcon(
  <><path d="M3 7h4l2-3h6l2 3h4v13H3Z" /><circle cx="12" cy="13" r="4" /></>,
);

export const EmailIcon = createIcon(
  <>
    <rect x="3" y="5" width="18" height="14" rx="2" />
    <path d="m3 6 9 7 9-7" />
  </>,
);

export const UploadIcon = createIcon(
  <><path d="M12 16V3m-5 5 5-5 5 5" /><path d="M4 15v5a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-5" /></>,
);

export const TrashIcon = createIcon(<><path d="M3 6h18M9 6V3h6v3M5 6l1 15h12l1-15M10 10v7M14 10v7" /></>);
export const LockIcon = createIcon(<><rect x="5" y="10" width="14" height="11" rx="2" /><path d="M8 10V6a4 4 0 0 1 8 0v4M12 14v3" /></>);
// Open the full page (Quick Access popovers).
export const ExpandIcon = createIcon(<path d="M14 4h6v6M10 20H4v-6M20 4l-7 7M4 20l7-7" />);
export const SettingsIcon = createIcon(<><path d="m9 3-.6 2.4-2 .9L4 5.6 2 9l1.8 1.7v2.6L2 15l2 3.4 2.4-.7 2 .9L9 21h4l.6-2.4 2-.9 2.4.7 2-3.4-1.8-1.7v-2.6L20 9l-2-3.4-2.4.7-2-.9L13 3z" /><circle cx="11" cy="12" r="3" /></>);
