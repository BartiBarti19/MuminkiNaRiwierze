import './AddMarkerButton.css'
import plusImage from '../assets/plus.png'
import peopleImage from '../assets/people.png'

function AddMarkerButton({pinMarkerStatus, onClick}) {
    let active = pinMarkerStatus ? 'active' : ''

    return (
        <button onClick={onClick} className={`${active} start-button z-1000`}>
            <div className='plus'
            style={{
                mask: `url("${plusImage}") center / contain no-repeat`,
                WebkitMask: `url("${plusImage}") center / contain no-repeat`,
            }}/>
        </button>
    )
}

export default AddMarkerButton;
